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
        softShoulders = true, chestBlend = true
    )

    @Test fun astraStartsOnAndParticipatesInReset() {
        assertEquals(all, AstraOptions.ALL)
        val session = BlossomViewportSessionState()
        assertEquals("the app starts with every Astra switch on", all, session.astra)
        session.astra = all
        assertEquals(6, session.astra.activeCount)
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
        checkSwitch(AstraOptions(hands = true), "palms", "hands")
        checkSwitch(AstraOptions(feet = true), "body", "toes")
        checkSwitch(AstraOptions(asymmetry = true), "chest")
        checkSwitch(AstraOptions(face = true), "head")
        checkSwitch(AstraOptions(softShoulders = true), "body")
        checkSwitch(AstraOptions(chestBlend = true), "chest")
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
}
