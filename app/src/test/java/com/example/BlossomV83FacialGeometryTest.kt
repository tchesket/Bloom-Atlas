package com.example

import com.example.ui.components.BlossomFaceHairV4Builder
import com.example.ui.components.BlossomUpperBodyBuilder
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BlossomV83FacialGeometryTest {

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
            assertTrue("$label vertex $i normal length $nLen should be ~1", nLen in 0.90f..1.10f)
        }
    }

    private fun v82BaselineState(
        mouthOpen: Float = 0f,
        eyeBlink: Float = 0f,
        betaSmoothNeckSeam: Boolean = false
    ) = VulvaDeformationState(
        betaClassicFacePolish = true,
        betaV81EyelidAndEyeRealism = true,
        betaV81NoseAndLipMouth = true,
        betaV81FacialContourAndSkin = true,
        betaV82FacialSculptAndNose = true,
        betaV82EyelidEyeIntegration = true,
        betaV82OpenMouthAndSkin = true,
        betaSmoothNeckSeam = betaSmoothNeckSeam,
        mouthOpen = mouthOpen,
        eyeBlink = eyeBlink
    )

    private fun v83State(
        mouthOpen: Float = 0f,
        eyeBlink: Float = 0f,
        betaSmoothNeckSeam: Boolean = false
    ) = v82BaselineState(
        mouthOpen = mouthOpen,
        eyeBlink = eyeBlink,
        betaSmoothNeckSeam = betaSmoothNeckSeam
    ).copy(
        betaV83AnatomicalFaceSculpt = true
    )

    @Test
    fun v83AppliesCleanBangsFramingAndRestoresBaselineHairBitIdenticallyWhenToggledOff() {
        val sceneV82 = VulvaAnatomySceneMesh()
        sceneV82.update(v82BaselineState(), includeLithotomyBody = true)
        val hairOff = extractFloatSnapshot(sceneV82.blossomHairMesh)
        val wispsOff = extractFloatSnapshot(sceneV82.blossomHairWispsMesh)

        val sceneV83 = VulvaAnatomySceneMesh()
        sceneV83.update(v83State(), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(sceneV83.blossomHairMesh, "v83 clean framing hair cap")
        assertFiniteWithUnitNormals(sceneV83.blossomHairWispsMesh, "v83 clean framing hair wisps")
        val hairOn = extractFloatSnapshot(sceneV83.blossomHairMesh)
        val wispsOn = extractFloatSnapshot(sceneV83.blossomHairWispsMesh)

        assertFalse("v83 hair cap should apply clean forehead framing", hairOff.contentEquals(hairOn))
        assertFalse("v83 hair wisps should apply clean even bangs framing", wispsOff.contentEquals(wispsOn))

        // Toggling v83 OFF must restore baseline hair meshes bit-identically
        sceneV83.update(v82BaselineState(), includeLithotomyBody = true)
        val hairRestored = extractFloatSnapshot(sceneV83.blossomHairMesh)
        val wispsRestored = extractFloatSnapshot(sceneV83.blossomHairWispsMesh)
        assertArrayEquals("Toggling v83 OFF must restore baseline hair cap bit-identically", hairOff, hairRestored, 0f)
        assertArrayEquals("Toggling v83 OFF must restore baseline hair wisps bit-identically", wispsOff, wispsRestored, 0f)
    }

    @Test
    fun v83EliminatesDorsalNoseBridgeHumpAndCreatesRecessedNostrils() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State(), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v83 head mesh")

        val data = extractFloatSnapshot(scene.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // Sample midline dorsal nose profile z(ly) at nasion (~+0.05), mid-bridge (~-0.06), and tip (~-0.194)
        var nasionZSum = 0f; var nasionN = 0
        var midBridgeZMax = Float.NEGATIVE_INFINITY
        var tipZMax = Float.NEGATIVE_INFINITY
        var nostrilZMin = Float.POSITIVE_INFINITY
        var alarRimZMax = Float.NEGATIVE_INFINITY

        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            val ax = abs(lp[0])
            val ly = lp[1]
            val lz = lp[2]
            if (lz < 0.45f) continue

            if (ax < 0.022f) {
                if (ly in 0.04f..0.075f) {
                    nasionZSum += lz
                    nasionN++
                }
                if (ly in -0.09f..-0.02f) {
                    midBridgeZMax = max(midBridgeZMax, lz)
                }
                if (ly in -0.200f..-0.158f) {
                    tipZMax = max(tipZMax, lz)
                }
            }
            // Oblique recessed nostril center around (ax = 0.037, ly = -0.210)
            if (abs(ax - 0.037f) < 0.014f && abs(ly + 0.210f) < 0.013f) {
                nostrilZMin = min(nostrilZMin, lz)
            }
            // Surrounding alar wing flare around (ax = 0.064, ly = -0.196)
            if (abs(ax - 0.064f) < 0.015f && abs(ly + 0.196f) < 0.014f) {
                alarRimZMax = max(alarRimZMax, lz)
            }
        }

        assertTrue("Should sample nasion midline vertices", nasionN > 0)
        val nasionZ = nasionZSum / nasionN
        val chordMidZ = nasionZ + (tipZMax - nasionZ) * ((0.055f - (-0.055f)) / (0.055f - (-0.174f)))
        assertTrue(
            "Nose tip ($tipZMax) must project cleanly beyond nasion ($nasionZ)",
            tipZMax > nasionZ + 0.07f
        )
        assertTrue(
            "Mid-bridge ($midBridgeZMax) must NOT bulge above straight nasion-to-tip chord ($chordMidZ)",
            midBridgeZMax <= chordMidZ + 0.018f
        )
        assertTrue(
            "Nostrils ($nostrilZMin) must be physically recessed relative to alar wings ($alarRimZMax)",
            nostrilZMin < alarRimZMax - 0.008f
        )
    }

    @Test
    fun v83UpperLipProjectsAheadOfLowerLipFixingDuckShelfProfile() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State(), includeLithotomyBody = true)
        val data = extractFloatSnapshot(scene.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var maxUpperLipZ = Float.NEGATIVE_INFINITY
        var maxLowerLipZ = Float.NEGATIVE_INFINITY

        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            val ax = abs(lp[0])
            val ly = lp[1]
            val lz = lp[2]
            if (lz < 0.50f || ax > 0.055f) continue

            // v83 upper lip vermilion center around ly = -0.376, lower lip around ly = -0.440
            if (ly in -0.398f..-0.356f) {
                maxUpperLipZ = max(maxUpperLipZ, lz)
            }
            if (ly in -0.474f..-0.424f) {
                maxLowerLipZ = max(maxLowerLipZ, lz)
            }
        }

        assertTrue(
            "Orthognathic profile: upper lip ($maxUpperLipZ) must project cleanly ahead of lower lip ($maxLowerLipZ)",
            maxUpperLipZ > maxLowerLipZ + 0.006f
        )
    }

    @Test
    fun v83LiftsSubmentalFloorEliminatingPelicanPouchEvenWithNeckSeamEnabled() {
        val sceneV82 = VulvaAnatomySceneMesh()
        sceneV82.update(v82BaselineState(betaSmoothNeckSeam = true), includeLithotomyBody = true)
        val d82 = extractFloatSnapshot(sceneV82.blossomHeadMesh)

        val sceneV83 = VulvaAnatomySceneMesh()
        sceneV83.update(v83State(betaSmoothNeckSeam = true), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(sceneV83.blossomHeadMesh, "v83 head with neck seam")
        val d83 = extractFloatSnapshot(sceneV83.blossomHeadMesh)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        // Inspect submental/under-chin anterior underside zone (ax < 0.25, world z in -0.15..+0.25, below chin y < 5.75)
        var minSubmentalY82 = Float.POSITIVE_INFINITY
        var minSubmentalY83 = Float.POSITIVE_INFINITY
        var maxLowerCheekW82 = 0f
        var maxLowerCheekW83 = 0f
        var minY82 = Float.POSITIVE_INFINITY; var maxY82 = Float.NEGATIVE_INFINITY
        var minY83 = Float.POSITIVE_INFINITY; var maxY83 = Float.NEGATIVE_INFINITY

        for (i in 0 until sceneV82.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val x2 = d82[b]; val y2 = d82[b + 1]; val z2 = d82[b + 2]
            val lp2 = BlossomUpperBodyBuilder.headWorldToLocal(x2, y2, z2)

            minY82 = min(minY82, y2); maxY82 = max(maxY82, y2)

            // Under-chin submental zone anterior to the neck cylinder (head-local lz in 0.14..0.46, below chin ly < -0.56)
            if (abs(lp2[0]) < 0.22f && lp2[2] in 0.14f..0.46f && lp2[1] < -0.56f) {
                minSubmentalY82 = min(minSubmentalY82, y2)
            }

            // Lower cheek/jaw width band (eliminating inverted-pear jowl fullness)
            if (lp2[1] in -0.58f..-0.30f && lp2[2] > 0.05f) maxLowerCheekW82 = max(maxLowerCheekW82, abs(lp2[0]))
        }

        for (i in 0 until sceneV83.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val x3 = d83[b]; val y3 = d83[b + 1]; val z3 = d83[b + 2]
            val lp3 = BlossomUpperBodyBuilder.headWorldToLocal(x3, y3, z3)

            minY83 = min(minY83, y3); maxY83 = max(maxY83, y3)

            if (abs(lp3[0]) < 0.22f && lp3[2] in 0.14f..0.46f && lp3[1] < -0.56f) {
                minSubmentalY83 = min(minSubmentalY83, y3)
            }

            if (lp3[1] in -0.58f..-0.30f && lp3[2] > 0.05f) maxLowerCheekW83 = max(maxLowerCheekW83, abs(lp3[0]))
        }

        assertTrue("Should sample submental floor vertices (v82=$minSubmentalY82, v83=$minSubmentalY83)", minSubmentalY82.isFinite() && minSubmentalY83.isFinite())
        assertTrue(
            "v83 submental floor ($minSubmentalY83) must sit cleanly higher than v82 sagging pelican pouch ($minSubmentalY82)",
            minSubmentalY83 > minSubmentalY82 + 0.015f
        )
        assertTrue(
            "v83 must keep a balanced feminine oval lower cheek/jaw contour (neither jowly nor pinched V-triangle: $maxLowerCheekW83)",
            maxLowerCheekW83 in 0.520f..0.585f
        )
        val height82 = maxY82 - minY82
        val height83 = maxY83 - minY83
        assertEquals("v83 must preserve classic head vertical proportions", height82, height83, 0.08f)
    }

    @Test
    fun v83IncreasesAnteriorFaceVertexDensityAndKeepsSmoothGlabellaAndSeamlessEyelids() {
        val sceneV82 = VulvaAnatomySceneMesh()
        sceneV82.update(v82BaselineState(), includeLithotomyBody = true)
        val d82 = extractFloatSnapshot(sceneV82.blossomHeadMesh)

        val sceneV83 = VulvaAnatomySceneMesh()
        sceneV83.update(v83State(), includeLithotomyBody = true)
        val d83 = extractFloatSnapshot(sceneV83.blossomHeadMesh)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var faceCount82 = 0
        var faceCount83 = 0
        var minGlabellaZ = Float.POSITIVE_INFINITY
        var maxGlabellaZ = Float.NEGATIVE_INFINITY

        assertTrue(
            "v83 head mesh (${sceneV83.blossomHeadMesh.vertexCount}) must be upgraded 340x300 ultra-detail (>100k) with 32-bit int indices",
            sceneV83.blossomHeadMesh.vertexCount > 100000 &&
                sceneV83.blossomHeadMesh.usesIntIndices &&
                sceneV83.blossomHeadMesh.intIndexBuffer != null
        )
        for (i in 0 until sceneV82.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp2 = BlossomUpperBodyBuilder.headWorldToLocal(d82[b], d82[b + 1], d82[b + 2])
            if (abs(lp2[0]) < 0.44f && lp2[1] in -0.58f..0.28f && lp2[2] > 0.35f) faceCount82++
        }
        for (i in 0 until sceneV83.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp3 = BlossomUpperBodyBuilder.headWorldToLocal(d83[b], d83[b + 1], d83[b + 2])
            if (abs(lp3[0]) < 0.44f && lp3[1] in -0.58f..0.28f && lp3[2] > 0.35f) faceCount83++

            if (abs(lp3[0]) < 0.07f && lp3[1] in 0.09f..0.22f && lp3[2] > 0.45f) {
                minGlabellaZ = min(minGlabellaZ, lp3[2])
                maxGlabellaZ = max(maxGlabellaZ, lp3[2])
            }
        }

        assertTrue(
            "v83 must cluster significantly more vertices in the anterior face ($faceCount83 vs $faceCount82)",
            faceCount83 > (faceCount82 * 2.5f).toInt()
        )
        assertTrue(
            "v83 glabella between eyebrows must remain smooth with zero dimple (spread=${maxGlabellaZ - minGlabellaZ})",
            (maxGlabellaZ - minGlabellaZ) < 0.045f
        )

        // Verify v83 seamless eyelid rims wrap cleanly outside eyeball spheres with finite unit normals
        val rims = sceneV83.blossomEyelidRimsMesh
        assertFiniteWithUnitNormals(rims, "v83 eyelid rims")
        val rimData = extractFloatSnapshot(rims)
        var maxMucosa = 0f
        var maxWetness = 0f
        for (i in 0 until rims.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(rimData[b], rimData[b + 1], rimData[b + 2])
            val side = if (lp[0] >= 0f) 1f else -1f
            val dx = lp[0] - side * BlossomFaceHairV4Builder.V4_EYE_CENTER_X
            val dy = lp[1] - BlossomFaceHairV4Builder.V4_EYE_CENTER_Y
            val dz = lp[2] - BlossomFaceHairV4Builder.CLASSIC_EYE_CENTER_Z
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            assertTrue("v83 eyelid rim vertex $i must stay outside eyeball ($dist)", dist >= BlossomFaceHairV4Builder.CLASSIC_EYE_RADIUS - 0.002f)
            maxMucosa = max(maxMucosa, rimData[b + 6])
            maxWetness = max(maxWetness, rimData[b + 7])
        }
        assertTrue("v83 eyelid rim mucosa ($maxMucosa) stays subtle", maxMucosa <= 0.28f)
        assertTrue("v83 eyelid rim wetness ($maxWetness) avoids glossy white outline", maxWetness <= 0.090f)
        assertFiniteWithUnitNormals(sceneV83.blossomEyelashesMesh, "v83 eyelashes")
    }

    @Test
    fun v83SessionAndDeformationDefaultsAndMidPoseToggleSafety() {
        assertFalse("VulvaDeformationState default keeps betaV83AnatomicalFaceSculpt false for legacy test isolation", VulvaDeformationState().betaV83AnatomicalFaceSculpt)
        val session = BlossomViewportSessionState()
        assertTrue("UI session enables betaV83AnatomicalFaceSculpt by default", session.betaV83AnatomicalFaceSculpt)
        session.disableAllBetaToggles()
        assertFalse("disableAllBetaToggles clears betaV83AnatomicalFaceSculpt", session.betaV83AnatomicalFaceSculpt)

        // Toggle v83 ON/OFF while head is turned, pitched, blinking, and mouth is open
        val scene = VulvaAnatomySceneMesh()
        val posedV82 = v82BaselineState(mouthOpen = 0.8f, eyeBlink = 0.7f, betaSmoothNeckSeam = true)
            .copy(headTurn = 0.65f, headPitch = -0.35f)
        scene.update(posedV82, includeLithotomyBody = true)
        scene.update(posedV82.copy(betaV83AnatomicalFaceSculpt = true), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v83 mid-pose head")
        assertFiniteWithUnitNormals(scene.blossomEyelidRimsMesh, "v83 mid-pose rims")
        assertFiniteWithUnitNormals(scene.blossomMouthInteriorMesh, "v83 mid-pose mouth interior")
        scene.update(posedV82.copy(betaV83AnatomicalFaceSculpt = false), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v82 restored mid-pose head")
    }

    @Test
    fun v83SoftFeminineOvalSilhouetteAndGentleSideProfile() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State(), includeLithotomyBody = true)
        val data = extractFloatSnapshot(scene.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var maxCheekW = 0f
        var maxJawW = 0f
        var maxChinBandW = 0f
        var maxNoseTipZ = Float.NEGATIVE_INFINITY
        var maxUpperLipZ = Float.NEGATIVE_INFINITY
        var maxLowerLipZ = Float.NEGATIVE_INFINITY
        var maxChinFrontZ = Float.NEGATIVE_INFINITY
        var chinBottomMidY = Float.POSITIVE_INFINITY
        var chinFrontMidY = Float.POSITIVE_INFINITY

        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            val ax = abs(lp[0])
            val ly = lp[1]
            val lz = lp[2]

            if (lz > 0.08f) {
                if (ly in -0.16f..0.04f) maxCheekW = max(maxCheekW, ax)
                if (ly in -0.50f..-0.36f) maxJawW = max(maxJawW, ax)
                if (ly in -0.66f..-0.54f && lz > 0.18f) maxChinBandW = max(maxChinBandW, ax)
            }
            if (ax < 0.035f && lz > 0.45f) {
                if (ly in -0.200f..-0.158f) maxNoseTipZ = max(maxNoseTipZ, lz)
                if (ly in -0.398f..-0.356f) maxUpperLipZ = max(maxUpperLipZ, lz)
                if (ly in -0.474f..-0.424f) maxLowerLipZ = max(maxLowerLipZ, lz)
                if (ly in -0.635f..-0.555f) {
                    if (lz > maxChinFrontZ) {
                        maxChinFrontZ = lz
                        chinFrontMidY = ly
                    }
                }
            }
            if (ax < 0.045f && lz in 0.25f..0.52f && ly < -0.57f) {
                chinBottomMidY = min(chinBottomMidY, ly)
            }
        }

        val jawToCheekRatio = maxJawW / maxCheekW
        assertTrue(
            "Soft feminine oval: jaw/cheek width ratio ($jawToCheekRatio, jaw=$maxJawW, cheek=$maxCheekW) must avoid pinched upside-down V-triangle",
            jawToCheekRatio in 0.72f..0.94f
        )
        assertTrue(
            "Rounded chin band width ($maxChinBandW) should form a gentle tapered feminine U-curve (neither needle point nor heavy square jaw)",
            maxChinBandW in 0.30f..0.42f
        )
        val noseAheadOfUpperLip = maxNoseTipZ - maxUpperLipZ
        assertTrue(
            "Nose tip projection ahead of upper lip ($noseAheadOfUpperLip) must stay soft and natural, not a sharp beak",
            noseAheadOfUpperLip in 0.075f..0.195f
        )
        assertTrue(
            "Closed chin front ($maxChinFrontZ) must sit gracefully near/behind lower lip ($maxLowerLipZ), not jutting forward",
            maxChinFrontZ <= maxLowerLipZ + 0.018f
        )
        assertTrue(
            "Chin underside ($chinBottomMidY) must curve organically beneath chin front apex ($chinFrontMidY) rather than forming a flat shelf",
            chinBottomMidY < chinFrontMidY - 0.03f
        )
    }

    @Test
    fun v83OpenMouthRotatesChinDownAndBackwardEliminatingChinKnife() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State(mouthOpen = 0f, betaSmoothNeckSeam = true), includeLithotomyBody = true)
        val closedData = extractFloatSnapshot(scene.blossomHeadMesh)

        scene.update(v83State(mouthOpen = 1.0f, betaSmoothNeckSeam = true), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v83 wide open mouth head")
        val openData = extractFloatSnapshot(scene.blossomHeadMesh)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var chinTipIdx = -1
        var bestChinZ = Float.NEGATIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(closedData[b], closedData[b + 1], closedData[b + 2])
            if (abs(lp[0]) < 0.04f && lp[1] in -0.70f..-0.57f && lp[2] > bestChinZ) {
                bestChinZ = lp[2]
                chinTipIdx = i
            }
        }
        assertTrue("Should locate anterior midline chin tip vertex", chinTipIdx >= 0)

        val cb = chinTipIdx * stride
        val closedLocal = BlossomUpperBodyBuilder.headWorldToLocal(closedData[cb], closedData[cb + 1], closedData[cb + 2])
        val openLocal = BlossomUpperBodyBuilder.headWorldToLocal(openData[cb], openData[cb + 1], openData[cb + 2])

        val dy = openLocal[1] - closedLocal[1]
        val dz = openLocal[2] - closedLocal[2]
        assertTrue(
            "Open mouth must drop the chin tip smoothly downward around TMJ hinge (dy=$dy, closedY=${closedLocal[1]}, openY=${openLocal[1]})",
            dy < -0.025f
        )
        assertTrue(
            "Open mouth must swing the chin tip backward rather than leaving a forward knife spike (dz=$dz, closedZ=${closedLocal[2]}, openZ=${openLocal[2]})",
            dz < -0.018f
        )
    }

    @Test
    fun v83WarmOralVaultAndTuckedLowerTeeth() {
        val sceneClosed = VulvaAnatomySceneMesh()
        sceneClosed.update(v83State(mouthOpen = 0f), includeLithotomyBody = true)
        val closedHeadData = extractFloatSnapshot(sceneClosed.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var maxClosedUpperLipZ = Float.NEGATIVE_INFINITY
        for (i in 0 until sceneClosed.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(closedHeadData[b], closedHeadData[b + 1], closedHeadData[b + 2])
            if (abs(lp[0]) < 0.055f && lp[1] in -0.398f..-0.356f && lp[2] > 0.50f) {
                maxClosedUpperLipZ = max(maxClosedUpperLipZ, lp[2])
            }
        }

        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State(mouthOpen = 1.0f), includeLithotomyBody = true)
        val mouth = scene.blossomMouthInteriorMesh
        assertFiniteWithUnitNormals(mouth, "v83 open mouth interior")

        val data = extractFloatSnapshot(mouth)
        var minVaultAo = Float.POSITIVE_INFINITY
        var maxVaultAbsX = 0f
        var maxVaultZ = Float.NEGATIVE_INFINITY
        var vaultCount = 0
        var maxUpperTeethZ = Float.NEGATIVE_INFINITY
        var minUpperTeethY = Float.POSITIVE_INFINITY
        var maxLowerTeethZ = Float.NEGATIVE_INFINITY
        var maxOpenTongueZ = Float.NEGATIVE_INFINITY
        var maxOpenTongueY = Float.NEGATIVE_INFINITY

        for (i in 0 until mouth.vertexCount) {
            val b = i * stride
            val m0 = data[b + 6]
            val ao = data[b + 8]
            val partId = data[b + 9]
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            if (partId < 0.5f) {
                minVaultAo = min(minVaultAo, ao)
                maxVaultAbsX = max(maxVaultAbsX, abs(lp[0]))
                maxVaultZ = max(maxVaultZ, lp[2])
                vaultCount++
            } else if (partId in 0.5f..1.5f && m0 > 0.65f && abs(lp[0]) < 0.14f) {
                if (lp[1] > -0.455f) {
                    maxUpperTeethZ = max(maxUpperTeethZ, lp[2])
                    minUpperTeethY = min(minUpperTeethY, lp[1])
                } else {
                    maxLowerTeethZ = max(maxLowerTeethZ, lp[2])
                }
            } else if (partId > 1.5f) {
                maxOpenTongueZ = max(maxOpenTongueZ, lp[2])
                maxOpenTongueY = max(maxOpenTongueY, lp[1])
            }
        }

        assertTrue("Should sample oral vault vertices", vaultCount > 0)
        assertTrue(
            "Oral vault AO ($minVaultAo) must stay warm dark burgundy (>= 0.30) rather than pitch-black void",
            minVaultAo >= 0.30f
        )
        assertTrue(
            "Oral vault width (maxAbsX=$maxVaultAbsX) and depth (maxZ=$maxVaultZ) must stay strictly recessed inside mouth corners so corners NEVER poke through cheek skin as black dots",
            maxVaultAbsX <= 0.135f && maxVaultZ <= 0.460f
        )
        assertTrue(
            "Upper teeth ($maxUpperTeethZ) must stay strictly recessed BEHIND upper lip ($maxClosedUpperLipZ) so teeth NEVER poke in front of the lip!",
            maxUpperTeethZ <= 0.590f && maxUpperTeethZ < maxClosedUpperLipZ - 0.045f
        )
        assertTrue(
            "Upper teeth incisal edge (minY=$minUpperTeethY) must peek cleanly in the visible open-mouth aperture without hanging low",
            minUpperTeethY in -0.436f..-0.414f
        )
        assertTrue(
            "Lower teeth ($maxLowerTeethZ) should sit tucked behind upper teeth ($maxUpperTeethZ) when open",
            maxLowerTeethZ < maxUpperTeethZ - 0.030f
        )
        assertTrue(
            "Open tongue must stay recessed behind upper teeth (tongueZ=$maxOpenTongueZ vs teethZ=$maxUpperTeethZ) and rest cleanly on lower oral floor (tongueY=$maxOpenTongueY)",
            maxOpenTongueZ < maxUpperTeethZ - 0.050f && maxOpenTongueY < -0.455f
        )

        // Verify crisp open-mouth U-pocket back wall behind 3D tongue/vault AND full plump forward lower lip
        // (CRITICAL REGRESSION CHECK: ZERO diagonal V-wedge skin wall protruding in front of the tongue!)
        val openHeadData = extractFloatSnapshot(scene.blossomHeadMesh)
        var maxOpenLowerLipZ = Float.NEGATIVE_INFINITY
        var minOpenSlitZ = Float.POSITIVE_INFINITY
        var maxApertureMidWallZ = Float.NEGATIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(openHeadData[b], openHeadData[b + 1], openHeadData[b + 2])
            if (abs(lp[0]) < 0.055f && lp[2] > 0.15f) {
                if (lp[1] in -0.600f..-0.530f) {
                    maxOpenLowerLipZ = max(maxOpenLowerLipZ, lp[2])
                }
                if (lp[1] in -0.525f..-0.405f) {
                    minOpenSlitZ = min(minOpenSlitZ, lp[2])
                }
            }
            if (abs(lp[0]) < 0.045f && lp[1] in -0.518f..-0.422f && lp[2] > 0.15f) {
                maxApertureMidWallZ = max(maxApertureMidWallZ, lp[2])
            }
        }
        assertTrue(
            "Open lower lip crest ($maxOpenLowerLipZ) must remain plump and strictly IN FRONT OF 3D tongue ($maxOpenTongueZ)",
            maxOpenLowerLipZ >= 0.590f && maxOpenTongueZ < maxOpenLowerLipZ - 0.070f
        )
        assertTrue(
            "Open inner slit back wall ($minOpenSlitZ) must plunge cleanly BEHIND oral vault & tongue (<= 0.320f)",
            minOpenSlitZ <= 0.320f
        )
        assertTrue(
            "True U-pocket regression check: NO midline head vertex inside open mouth aperture ($maxApertureMidWallZ) may protrude near or in front of the 3D tongue ($maxOpenTongueZ)",
            maxApertureMidWallZ < maxOpenTongueZ - 0.080f
        )

        // Verify partial mouth opening (0.25) clears the thin inner slit behind upper teeth immediately (zero mid-animation teeth clipping!)
        scene.update(v83State(mouthOpen = 0.25f), includeLithotomyBody = true)
        val partHeadData = extractFloatSnapshot(scene.blossomHeadMesh)
        var minPartialSlitZ = Float.POSITIVE_INFINITY
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(partHeadData[b], partHeadData[b + 1], partHeadData[b + 2])
            if (abs(lp[0]) < 0.055f && lp[1] in -0.490f..-0.405f && lp[2] > 0.15f) {
                minPartialSlitZ = min(minPartialSlitZ, lp[2])
            }
        }
        assertTrue(
            "Partial open slit ($minPartialSlitZ) must already clear cleanly behind upper teeth ($maxUpperTeethZ) at mouthOpen=0.25",
            minPartialSlitZ < maxUpperTeethZ - 0.060f
        )
    }

    @Test
    fun v83AllowsGentleBackwardHeadTiltWithCleanNormals() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State().copy(headPitch = 0f), includeLithotomyBody = true)
        val neutralPt = BlossomUpperBodyBuilder.transformHeadPoint(0f, -0.60f, 0.65f, headTurn = 0f, headPitch = 0f)

        scene.update(v83State().copy(headPitch = -0.42f), includeLithotomyBody = true)
        assertFiniteWithUnitNormals(scene.blossomHeadMesh, "v83 backward tilted head")
        assertFiniteWithUnitNormals(scene.blossomEyesMesh, "v83 backward tilted eyes")
        assertFiniteWithUnitNormals(scene.blossomEyelidRimsMesh, "v83 backward tilted eyelid rims")
        val tiltedPt = BlossomUpperBodyBuilder.transformHeadPoint(0f, -0.60f, 0.65f, headTurn = 0f, headPitch = -0.42f)

        assertTrue(
            "Backward head tilt (-0.42f) must lift the anterior chin smoothly upward (neutralY=${neutralPt[1]}, tiltedY=${tiltedPt[1]})",
            tiltedPt[1] > neutralPt[1] + 0.05f
        )
    }

    @Test
    fun v83ChinAndJawUndersideStayCleanWithoutDarkAoRing() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(v83State(betaSmoothNeckSeam = true), includeLithotomyBody = true)
        val data = extractFloatSnapshot(scene.blossomHeadMesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX

        var minChinJawAo = Float.POSITIVE_INFINITY
        var sampled = 0
        for (i in 0 until scene.blossomHeadMesh.vertexCount) {
            val b = i * stride
            val lp = BlossomUpperBodyBuilder.headWorldToLocal(data[b], data[b + 1], data[b + 2])
            val ao = data[b + 8]
            // Anterior chin/jaw underside region where dark coloration ring previously appeared
            if (abs(lp[0]) < 0.42f && lp[1] in -0.82f..-0.54f && lp[2] > 0.14f) {
                minChinJawAo = min(minChinJawAo, ao)
                sampled++
            }
        }
        assertTrue("Should sample chin/jaw underside vertices", sampled > 50)
        assertTrue(
            "v83 chin/jaw underside vertex AO ($minChinJawAo) must stay clean & bright (>= 0.86f) with zero dark ring",
            minChinJawAo >= 0.86f
        )
    }
}

