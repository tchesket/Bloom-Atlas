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
    private val all = AstraOptions(hands = true, feet = true, asymmetry = true, face = true)

    @Test fun astraStartsOffAndParticipatesInReset() {
        val session = BlossomViewportSessionState()
        assertEquals(AstraOptions(), session.astra)
        session.astra = all
        assertEquals(4, session.astra.activeCount)
        session.disableAllBetaToggles()
        assertEquals(AstraOptions(), session.astra)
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
            ).mapValues { it.value.vertexData.copyOf() }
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
