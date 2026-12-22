package com.example

import com.example.ui.components.BlossomNasalSurface
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BlossomNostrilTest {
    // One head-local unit is 1.254 model units of about 11 cm.
    private val mm = 1.254f * 110f

    @Test
    fun herNostrilsAreOpeningsInsideARimNotShallowDimples() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(VulvaDeformationState(betaV84CraniofacialSdf = true), includeLithotomyBody = true)
        val rest = scene.blossomHeadRigCache.headRestPosNorm
        var rim = 0f
        var rimCount = 0
        var floor = 0f
        var floorCount = 0
        for (i in 0 until rest.size / 6) {
            val l = BlossomUpperBodyBuilder.v84HeadWorldToLocal(rest[i * 6], rest[i * 6 + 1], rest[i * 6 + 2])
            if (abs(l[0]) > 0.12f || l[1] !in -0.30f..-0.20f || l[2] < 0.76f) continue
            val r = BlossomNasalSurface.aperture(abs(l[0]), l[1], l[2])
            // Height out of the sloping underside of her nose.
            val h = -0.877f * l[1] + 0.48f * l[2]
            if (r in 1.15f..1.35f) { rim += h; rimCount++ }
            if (r < 0.35f) { floor += h; floorCount++ }
        }
        assertTrue("rim $rimCount, floor $floorCount", rimCount > 20 && floorCount > 10)
        val depth = (rim / rimCount - floor / floorCount) * mm
        assertTrue("her nostrils are only %.1f mm deep".format(depth), depth > 2.5f)
    }
}
// AI Studio sync refresh 2026-12-22
