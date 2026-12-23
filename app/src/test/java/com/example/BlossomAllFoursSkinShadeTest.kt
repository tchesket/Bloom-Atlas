package com.example

import com.example.ui.components.AstraOptions
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BlossomAllFoursSkinShadeTest {

    @Test
    fun allFoursLiftsTheTableShadowOffHerBackAndKeepsTheCreases() {
        val scene = VulvaAnatomySceneMesh()
        val mesh = scene.blossomBodyMesh
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val supine = VulvaDeformationState()
        scene.update(supine, includeLithotomyBody = true)
        val rest = mesh.vertexData.copyOf()
        for (astra in listOf(AstraOptions.ALL, AstraOptions())) {
            scene.update(supine.copy(allFoursMode = true, astra = astra), includeLithotomyBody = true)
            val posed = mesh.vertexData.copyOf()
            var back = 0
            var darkest = 1f
            var cleft = 1f
            var front = 0
            for (i in rest.indices step stride) {
                val x = rest[i]
                val y = rest[i + 1]
                // The skin of the mid and lower back faces the ceiling now; nothing occludes it.
                if (rest[i + 5] < -0.6f && abs(x) < 1.0f && y in 0.6f..3.2f) {
                    back++
                    darkest = minOf(darkest, posed[i + 8])
                }
                if (abs(x) < 0.08f && y in -1.10f..-0.85f && rest[i + 2] < -0.30f) cleft = minOf(cleft, posed[i + 8])
                if (rest[i + 5] > 0.2f && posed[i + 8] != rest[i + 8]) front++
            }
            val stats = "astra=${astra.activeCount}: back vertices=$back, darkest back AO=$darkest, cleft AO=$cleft"
            println(stats)
            assertTrue(stats, back > 50 && darkest > 0.95f)
            assertTrue("The gluteal cleft lost its crease shadow: $stats", cleft < 0.75f)
            assertEquals("Front-facing skin changed its shading", 0, front)
        }
        scene.update(supine, includeLithotomyBody = true)
        assertTrue("Return to On Back restores the table shadow", rest.contentEquals(mesh.vertexData))
    }

    @Test
    fun allFoursLiftsTheFoldShadowOffTheTopsOfHerButtocks() {
        // On her back each buttock rolls onto the table in a fold with a soft shadow. On all fours that skin forms the
        // tops of the buttocks, squeezed between the cheek and the back of the thigh, and its shadow ended there in a
        // line across both cheeks. It is lifted with the table's shadow.
        val scene = VulvaAnatomySceneMesh()
        val mesh = scene.blossomBodyMesh
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val supine = VulvaDeformationState()
        scene.update(supine, includeLithotomyBody = true)
        val rest = mesh.vertexData.copyOf()
        scene.update(supine.copy(allFoursMode = true), includeLithotomyBody = true)
        val posed = mesh.vertexData.copyOf()
        var fold = 0
        var deepest = 1f
        var worst = 0f
        for (i in rest.indices step stride) {
            if (rest[i + 5] >= 0.15f) continue
            val f = BlossomSdfBodyBuilder.infraglutealFoldAo(rest[i], rest[i + 1], rest[i + 2], supine.betaSoftButtockTable)
            if (f > 0.95f) continue
            fold++
            deepest = minOf(deepest, f)
            worst = maxOf(worst, minOf(1f, rest[i + 8] / f) - posed[i + 8])
        }
        val stats = "fold vertices=$fold, deepest fold shadow=$deepest, largest shadow left on all fours=$worst"
        println(stats)
        assertTrue(stats, fold > 20 && deepest < 0.9f)
        assertTrue(stats, worst < 1e-4f)
        scene.update(supine, includeLithotomyBody = true)
        assertTrue("Return to On Back restores the fold shadow", rest.contentEquals(mesh.vertexData))
    }
}
// AI Studio sync refresh 2026-12-22
