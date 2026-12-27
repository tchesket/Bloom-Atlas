package com.example

import com.example.ui.components.AstraOptions
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BlossomAstraTest {
    private val all = AstraOptions(
        hands = true, feet = true, asymmetry = true, face = true,
        softShoulders = true, chestBlend = true, bodyRealism = true, unloadAllFours = true
    )

    @Test fun astraStartsOnAndParticipatesInReset() {
        assertEquals(all, AstraOptions.ALL)
        val session = BlossomViewportSessionState()
        assertEquals("the app starts with every Astra switch on", all, session.astra)
        session.astra = all
        assertEquals(8, session.astra.activeCount)
        session.disableAllBetaToggles()
        assertEquals(AstraOptions(), session.astra)
    }

    @Test fun chestBlendFollowsArmPressureAndReusesStationaryMesh() {
        val scene = VulvaAnatomySceneMesh()
        val rest = VulvaDeformationState(
            breastSize = 0.8f, astra = AstraOptions(chestBlend = true, asymmetry = true)
        )
        val chest = scene.blossomBreastsMesh
        scene.update(rest, includeLithotomyBody = true)
        val original = chest.vertexData.copyOf()
        val pose = rest.copy(selfSpreadPose = 0.7f)
        scene.update(pose, includeLithotomyBody = true)
        assertTrue(!original.contentEquals(chest.vertexData))
        val version = chest.vertexVersion
        scene.update(pose, includeLithotomyBody = true)
        assertEquals(version, chest.vertexVersion)
        scene.update(rest, includeLithotomyBody = true)
        assertTrue(original.contentEquals(chest.vertexData))
    }

    @Test fun bodyRealismLeavesPelvisAndFaceUntouchedInMotion() {
        val scene = VulvaAnatomySceneMesh()
        val pose = VulvaDeformationState(
            astra = all.copy(bodyRealism = false),
            rightArmPose = BlossomArmPose.UPPER_CHEST_REST, rightArmProgress = 1f,
            rightLegExtend = 0.66f, headTurn = 0.32f
        )
        fun DynamicGlMesh.upload() = FloatArray(vertexData.size).also { values ->
            vertexBuffer.duplicate().apply { position(0) }.get(values)
        }
        scene.update(pose, includeLithotomyBody = true)
        val body = scene.blossomBodyMesh
        val before = body.upload()
        val unchanged = listOf(scene.blossomHeadMesh, scene.pelvisMesh,
            scene.blossomVulvaPatchMesh, scene.labiaHoodArchMesh, scene.glansMesh)
        val snapshots = unchanged.map { it.upload() }
        scene.update(pose.copy(astra = all), includeLithotomyBody = true)
        unchanged.forEachIndexed { i, m -> assertTrue(snapshots[i].contentEquals(m.upload())) }
        val after = body.upload()
        var arms = 0
        var legs = 0
        var abdomen = 0
        for (v in 0 until body.vertexCount) {
            val offset = v * DynamicGlMesh.FLOATS_PER_VERTEX
            if ((0..5).all { before[offset + it] == after[offset + it] }) continue
            val x = abs(scene.blossomBodyBindHoleData[v * 4] * 0.64f)
            val y = scene.blossomBodyBindHoleData[v * 4 + 1] * 1.02f - 0.06f
            when {
                y < -1.18f && x > 0.82f -> legs++
                y > 0.60f && x > 1.35f -> arms++
                y > 1.10f && y < 3.08f -> abdomen++
                else -> error("Unexpected displacement at ($x, $y)")
            }
        }
        assertTrue(arms > 100 && legs > 100 && abdomen > 100)
        scene.update(pose, includeLithotomyBody = true)
        assertTrue(before.contentEquals(body.upload()))
    }

    @Test fun switchesAreIndependentAndRestoreTheSamePose() {
        val scene = VulvaAnatomySceneMesh()
        val rest = VulvaDeformationState(betaV84CraniofacialSdf = true, betaV83AnatomicalFaceSculpt = true)
        fun snapshot(state: VulvaDeformationState): Map<String, FloatArray> = with(scene) {
            update(state, includeLithotomyBody = true)
            mapOf(
                "body" to blossomBodyMesh, "toes" to blossomToesMesh, "hands" to blossomHandsMesh,
                "palms" to blossomPalmsMesh, "nails" to blossomNailsMesh, "chest" to blossomBreastsMesh,
                "head" to blossomHeadMesh, "eyes" to blossomEyesMesh, "hair" to blossomHairMesh
            ).mapValues { (_, mesh) ->
                // Read what is actually uploaded, including render-only corrections.
                FloatArray(mesh.vertexData.size).also { values ->
                    mesh.vertexBuffer.duplicate().apply { position(0) }.get(values)
                }
            }
        }
        val baseline = snapshot(rest)
        fun checkSwitch(options: AstraOptions, vararg changed: String) {
            val result = snapshot(rest.copy(astra = options))
            assertEquals(changed.toSet(), result.keys.filterNot { result[it]!!.contentEquals(baseline[it]!!) }.toSet())
        }
        checkSwitch(AstraOptions(hands = true), "palms", "hands", "nails")
        checkSwitch(AstraOptions(feet = true), "body", "toes")
        checkSwitch(AstraOptions(asymmetry = true), "chest")
        checkSwitch(AstraOptions(face = true), "head")
        checkSwitch(AstraOptions(softShoulders = true), "body")
        checkSwitch(AstraOptions(chestBlend = true), "chest")
        checkSwitch(AstraOptions(bodyRealism = true), "body")
        checkSwitch(AstraOptions())

        val pose = rest.copy(
            rightArmPose = BlossomArmPose.UPPER_CHEST_REST, rightArmProgress = 1f,
            rightLegExtend = 0.66f, leftToeWiggle = 0.25f, betaRealismRelaxedHands = true,
            headTurn = 0.23f, leftBreastX = 0.12f
        )
        val posed = snapshot(pose)
        val enabled = snapshot(pose.copy(astra = all))
        val restored = snapshot(pose)
        for ((name, vertices) in enabled) {
            assertTrue("Restored $name", restored[name]!!.contentEquals(posed[name]!!))
            for (i in vertices.indices step DynamicGlMesh.FLOATS_PER_VERTEX) {
                val x = vertices[i + 3]
                val y = vertices[i + 4]
                val z = vertices[i + 5]
                assertTrue("Invalid $name normal", abs(x * x + y * y + z * z - 1f) < 0.005f)
            }
        }
    }

    /** The skin swap for all fours used to overwrite the shaped soles, there and after lying back down. */
    @Test fun footShapingSurvivesTurningOntoAllFoursAndBack() {
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val rest = VulvaDeformationState(astra = all)
        val plain = rest.copy(astra = all.copy(feet = false))
        fun VulvaAnatomySceneMesh.feet(state: VulvaDeformationState, picked: List<Int>? = null): Pair<List<Int>, List<Float>> {
            update(state, includeLithotomyBody = true)
            val data = blossomBodyMesh.vertexData
            val vertices = picked ?: (0 until blossomBodyMesh.vertexCount).filter { data[it * stride + 1] < -4.70f }
            return vertices to vertices.flatMap { v -> (0..5).map { data[v * stride + it] } }
        }
        val (vertices, shaped) = VulvaAnatomySceneMesh().feet(rest)
        val unshaped = VulvaAnatomySceneMesh().feet(plain, vertices).second
        val scene = VulvaAnatomySceneMesh()
        scene.feet(rest)
        val fours = scene.feet(rest.copy(allFoursMode = true), vertices).second
        assertEquals("shape on all fours does not depend on how she got there",
            VulvaAnatomySceneMesh().feet(rest.copy(allFoursMode = true), vertices).second, fours)
        assertEquals("lying back down keeps the shaped feet", shaped, scene.feet(rest, vertices).second)
        scene.feet(rest.copy(allFoursMode = true))
        assertEquals("the switch still restores the plain feet", unshaped, scene.feet(plain, vertices).second)
    }
}
// AI Studio sync refresh 2026-12-22
