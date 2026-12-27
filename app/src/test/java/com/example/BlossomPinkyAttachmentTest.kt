package com.example

import com.example.ui.components.AstraOptions
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BlossomPinkyAttachmentTest {

    /**
     * The hand's little-finger edge runs on into the pinky's outer side. The palm used to stand ~5 mm proud of the
     * pinky where it starts, then drop inside it, leaving a ledge at the pinky's root.
     */
    @Test
    fun thePalmsLittleFingerEdgeRunsIntoThePinkyWithoutALedge() {
        val s = DynamicGlMesh.FLOATS_PER_VERTEX
        val cols = BlossomUpperBodyBuilder.PALM_COLS
        val rows = BlossomUpperBodyBuilder.PALM_ROWS
        val fc = BlossomUpperBodyBuilder.FINGER_COLS
        val fr = BlossomUpperBodyBuilder.FINGER_ROWS
        for (astra in listOf(true, false)) {
            val scene = VulvaAnatomySceneMesh()
            scene.update(VulvaDeformationState(astra = if (astra) AstraOptions.ALL else AstraOptions()), includeLithotomyBody = true)
            val palm = scene.blossomPalmsMesh.vertexData
            val hands = scene.blossomHandsMesh.vertexData
            for (hand in 0..1) {
                // The palm's outline (widest point of each row) along the hand.
                val rowY = FloatArray(rows); val rowX = FloatArray(rows)
                for (r in 0 until rows) {
                    var mx = 0f; var my = 0f
                    for (c in 0 until cols) {
                        val o = (hand * rows * cols + r * cols + c) * s
                        if (abs(palm[o]) > mx) { mx = abs(palm[o]); my = palm[o + 1] }
                    }
                    rowX[r] = mx; rowY[r] = my
                }
                fun palmEdgeAt(y: Float): Float {
                    for (r in 0 until rows - 1) {
                        val y0 = rowY[r]; val y1 = rowY[r + 1]
                        if ((y - y0) * (y - y1) <= 0f && y0 != y1) return rowX[r] + (rowX[r + 1] - rowX[r]) * (y - y0) / (y1 - y0)
                    }
                    return 0f
                }
                // The pinky's outer side over its first rows, where it rises out of the palm.
                val pinky = (hand * 5 + 4) * fc * fr
                var worst = 0f
                for (r in 0 until 6) {
                    var mx = 0f; var my = 0f
                    for (c in 0 until fc) {
                        val o = (pinky + r * fc + c) * s
                        if (abs(hands[o]) > mx) { mx = abs(hands[o]); my = hands[o + 1] }
                    }
                    worst = maxOf(worst, palmEdgeAt(my) - mx)
                }
                println("PINKY astra=$astra hand=$hand palmProudOfPinky=%.4f".format(worst))
                assertTrue("The palm stands %.3f proud of the pinky at its root (astra=$astra, hand=$hand)".format(worst), worst < 0.015f)
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
