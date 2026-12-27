package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomSpreadTransitionTest {
    private fun wrist(side: Float, from: BlossomArmPose, to: BlossomArmPose, t: Float) =
        BlossomArmIkRig.solveBlendedSideArmTransition(side, from, to, t).wrist

    @Test
    fun oneHandToTwoHandSpreadGlidesLowAcrossTheVulvaInsteadOfViaRest() {
        for (side in listOf(-1f, 1f)) {
            for ((from, to) in listOf(
                BlossomArmPose.SPREAD_LABIA_1H_V to BlossomArmPose.SPREAD_LABIA_2H,
                BlossomArmPose.SPREAD_LABIA_2H to BlossomArmPose.SPREAD_LABIA_1H_V
            )) {
                val a = wrist(side, from, to, 0f)
                val b = wrist(side, from, to, 1f)
                val rest = BlossomArmIkRig.solveSideArmPose(side, BlossomArmPose.REST, 0f).wrist
                var maxLift = 0f
                var minFromRest = Float.MAX_VALUE
                for (i in 1 until 20) {
                    val t = i / 20f
                    val w = wrist(side, from, to, t)
                    val u = t * t * (3f - 2f * t)
                    val lineZ = a.z + (b.z - a.z) * u
                    maxLift = maxOf(maxLift, w.z - lineZ)
                    minFromRest = minOf(minFromRest, (w - rest).len())
                }
                val endsFromRest = minOf((a - rest).len(), (b - rest).len())
                assertTrue("$from -> $to (side $side): hand lifts only a little off the vulva (lift $maxLift)", maxLift <= 0.20f)
                assertTrue("$from -> $to (side $side): hand never heads back to rest ($minFromRest vs $endsFromRest)", minFromRest >= endsFromRest * 0.8f)
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
