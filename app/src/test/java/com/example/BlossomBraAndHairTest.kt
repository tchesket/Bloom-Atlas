package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomBraBuilder
import com.example.ui.components.BlossomCraniofacialV84Builder
import com.example.ui.components.BlossomCraniofacialV84HairBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomUpperBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.BlossomViewportSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BlossomBraAndHairTest {

    private fun extractFloatSnapshot(mesh: DynamicGlMesh): FloatArray {
        val out = FloatArray(mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX)
        val buf = mesh.vertexBuffer.duplicate()
        buf.position(0)
        buf.get(out)
        return out
    }

    private fun assertFiniteWithUnitNormals(mesh: DynamicGlMesh, label: String) {
        val data = extractFloatSnapshot(mesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        assertTrue("$label should have vertices", mesh.vertexCount > 0)
        for (i in 0 until mesh.vertexCount) {
            val b = i * stride
            for (k in 0 until stride) {
                assertTrue("$label vert $i field $k must be finite", data[b + k].isFinite())
            }
            val nx = data[b + 3]; val ny = data[b + 4]; val nz = data[b + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("$label vert $i normal length $len should be ~1", len in 0.92f..1.08f)
        }
    }

    @Test
    fun v84BobHairPassesOutsideTheEarsWithoutPenetration() {
        // The bob covers the ears; no hair card may pass inside the ear (the rim showed through the hair)
        val head = BlossomCraniofacialV84Builder.buildV84HeadMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val headData = extractFloatSnapshot(head.mesh)
        val step = 0.025f
        fun bin(v: Float, lo: Float) = ((v - lo) / step).toInt()
        val earMax = Array(20) { FloatArray(12) { -1f } }
        for (i in head.headNeckVertCount until head.mesh.vertexCount) {
            val b = i * stride
            val l = BlossomUpperBodyBuilder.v84HeadWorldToLocal(headData[b], headData[b + 1], headData[b + 2])
            if (abs(l[0]) < 0.30f) continue
            val yb = bin(l[1], -0.25f); val zb = bin(l[2], -0.22f)
            if (yb in 0 until 20 && zb in 0 until 12) earMax[yb][zb] = max(earMax[yb][zb], abs(l[0]))
        }
        val hair = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh()
        val data = extractFloatSnapshot(hair)
        var worst = Float.POSITIVE_INFINITY
        var worstAt = ""
        for (i in 0 until hair.vertexCount) {
            val b = i * stride
            val l = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[b], data[b + 1], data[b + 2])
            val ax = abs(l[0])
            if (ax < 0.45f || ax > 0.85f) continue
            val yb = bin(l[1], -0.25f); val zb = bin(l[2], -0.22f)
            if (yb !in 0 until 20 || zb !in 0 until 12 || earMax[yb][zb] < 0f) continue
            val gap = ax - earMax[yb][zb]
            if (gap < worst) { worst = gap; worstAt = "y=%.3f z=%.3f x=%.3f ear=%.3f".format(l[1], l[2], ax, earMax[yb][zb]) }
        }
        assertTrue("Hair must pass at least 0.004 outside the ear (worst gap $worst at $worstAt)", worst >= 0.004f)
    }

    @Test
    fun v84BobHairEndsJustBelowTheJawWithoutClippingTorsoOrMattress() {
        // Refined head: sleek jaw-length bob — the hem sits just below the jaw, nowhere near the shoulders
        val hairLocks = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh()
        assertFalse("Bob hair must fit in 16-bit indices", hairLocks.usesIntIndices)
        assertFiniteWithUnitNormals(hairLocks, "bob hair locks")
        val data = extractFloatSnapshot(hairLocks)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val chinY = BlossomUpperBodyBuilder.v84HeadLocalToWorld(0f, -0.70f, 0f)[1]
        val lowestY = BlossomUpperBodyBuilder.v84HeadLocalToWorld(0f, -0.88f, 0f)[1]
        var minY = Float.POSITIVE_INFINITY
        var minMatClearance = Float.POSITIVE_INFINITY
        var minTorsoSdf = Float.POSITIVE_INFINITY
        for (i in 0 until hairLocks.vertexCount) {
            val b = i * stride
            val wx = data[b]; val wy = data[b + 1]; val wz = data[b + 2]
            minY = min(minY, wy)
            minMatClearance = min(minMatClearance, wz - BlossomBodyBuilder.mattressSurfaceZ(wy))
            if (wy < 5.36f) minTorsoSdf = min(minTorsoSdf, BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz))
        }
        assertTrue("Bob hem ($minY) must fall below the chin ($chinY)", minY < chinY)
        assertTrue("Bob hem ($minY) must stay above head-local y -0.88 ($lowestY): a bob, not shoulder length", minY > lowestY)
        assertTrue("Bob hair must stay above the mattress (min clearance=$minMatClearance)", minMatClearance >= 0.025f)
        assertTrue("Bob hair must clear the shoulders and upper torso (min SDF=$minTorsoSdf)", minTorsoSdf >= -0.008f)
    }

    @Test
    fun v84BobHemIsUnevenAndTheCrownApexIsCoveredByLocks() {
        // Round 4: the bob's cut edge scatters in length (old hem: one near-level line, length spread 0.015) and
        // lock roots reach the crown whorl (old roots stopped ~0.15 short of it, leaving the bare cap as a disc)
        val mesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh()
        val data = extractFloatSnapshot(mesh)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val tipYs = ArrayList<Float>()
        var nearestRoot = Float.POSITIVE_INFINITY
        for (i in 0 until mesh.vertexCount) {
            val b = i * stride
            val l = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[b], data[b + 1], data[b + 2])
            val t = data[b + 6]; val u = data[b + 7]; val enc = data[b + 9]
            val volumetricNonBang = enc >= 0.99f && enc < 1.99f
            if (volumetricNonBang && t >= 0.999f && abs(u - 0.5f) < 0.01f && l[1] < -0.55f) tipYs.add(l[1])
            if (t <= 0.10f) nearestRoot = min(nearestRoot, sqrt((l[0] - 0.006f) * (l[0] - 0.006f) + (l[2] + 0.13f) * (l[2] + 0.13f)))
        }
        assertTrue("must sample bob hem tips (${tipYs.size})", tipYs.size >= 80)
        val mean = tipYs.average()
        val sd = sqrt(tipYs.sumOf { (it - mean) * (it - mean) } / tipYs.size)
        assertTrue("bob hem must be uneven, not one level line (length spread=$sd)", sd >= 0.020)
        assertTrue("lock roots must reach the crown whorl (nearest root=$nearestRoot)", nearestRoot < 0.05f)
    }

    @Test
    fun v84BobTurnsInBelowBothCheekbones() {
        val mesh = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh()
        val data = extractFloatSnapshot(mesh)
        val cheek = FloatArray(2)
        val hem = FloatArray(2)
        for (b in data.indices step DynamicGlMesh.FLOATS_PER_VERTEX) {
            val p = BlossomUpperBodyBuilder.v84HeadWorldToLocal(data[b], data[b + 1], data[b + 2])
            val side = if (p[0] < 0f) 0 else 1
            val width = abs(p[0])
            if (p[1] in -0.48f..-0.31f) cheek[side] = max(cheek[side], width)
            // The first material coordinate runs from root to tip. Exclude the short crown locks.
            if (p[1] < -0.61f && data[b + 6] > 0.995f) hem[side] = max(hem[side], width)
        }
        for (side in cheek.indices) {
            assertTrue("Missing side layers on side $side", hem[side] > 0.40f)
            assertTrue("Bob should turn inward on side $side (cheek=${cheek[side]}, hem=${hem[side]})",
                cheek[side] - hem[side] > 0.06f)
        }
    }

    @Test
    fun v84LengthenedHairReachesShouldersWithoutClippingTorsoOrMattress() {
        // The long layered cut (still fitted onto the MakeHuman head)
        val hairLocks = BlossomCraniofacialV84HairBuilder.buildV84ReferenceHairLocksMesh(bob = false)
        assertFalse("Lengthened v84 hair must fit in 16-bit indices", hairLocks.usesIntIndices)
        assertFiniteWithUnitNormals(hairLocks, "lengthened v84 hair locks")

        val data = extractFloatSnapshot(hairLocks)
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        var minY = Float.POSITIVE_INFINITY
        var minTorsoSdf = Float.POSITIVE_INFINITY
        var minMatClearance = Float.POSITIVE_INFINITY
        var shoulderZoneVerts = 0

        for (i in 0 until hairLocks.vertexCount) {
            val b = i * stride
            val wx = data[b]; val wy = data[b + 1]; val wz = data[b + 2]
            minY = min(minY, wy)
            val matClear = wz - BlossomBodyBuilder.mattressSurfaceZ(wy)
            minMatClearance = min(minMatClearance, matClear)
            if (wy < 5.36f) {
                shoulderZoneVerts++
                val dBody = BlossomSdfBodyBuilder.evaluateBodySdf(wx, wy, wz)
                minTorsoSdf = min(minTorsoSdf, dBody)
            }
        }

        assertTrue(
            "Lengthened v84 hair minY ($minY) must reach past neck onto collarbone/upper shoulders (< 4.82f)",
            minY < 4.82f && minY > 4.20f
        )
        assertTrue(
            "Substantial shoulder-draping hair vertices must exist below y=5.36 (got $shoulderZoneVerts)",
            shoulderZoneVerts >= 1500
        )
        assertTrue(
            "Lengthened hair must stay cleanly above the mattress (min clearance=$minMatClearance >= 0.025f)",
            minMatClearance >= 0.025f
        )
        assertTrue(
            "Lengthened hair must clear shoulders and upper torso cleanly (min SDF=$minTorsoSdf >= -0.008f)",
            minTorsoSdf >= -0.008f
        )
    }

    @Test
    fun fittedBraDefaultsOffTogglesCleanlyAndClearsBreastsTorsoAndMattressAcrossSizes() {
        assertFalse("Session showBra must default to false", BlossomViewportSessionState().showBra)
        assertFalse("Deformation state showBra must default to false", VulvaDeformationState().showBra)

        val scene = VulvaAnatomySceneMesh()
        scene.update(VulvaDeformationState(betaV84CraniofacialSdf = true, showBra = false), includeLithotomyBody = true)
        assertTrue("blossomBraMeshes must be empty when showBra is false", scene.blossomBraMeshes.isEmpty())

        val sizeConfigs = listOf(
            0.12f to 0.0f,  // Petite
            0.50f to 0.0f,  // Medium default
            1.00f to 0.45f  // Full + boosted
        )

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        for ((size, boost) in sizeConfigs) {
            scene.update(
                VulvaDeformationState(
                    betaV84CraniofacialSdf = true,
                    breastSize = size,
                    betaBreastSizeBoost = boost,
                    showBra = true
                ),
                includeLithotomyBody = true
            )
            assertEquals("Exactly 1 fitted bra mesh should be active", 1, scene.blossomBraMeshes.size)
            val braMesh = scene.blossomBraMeshes.first()
            assertFalse("Bra mesh must fit in 16-bit indices", braMesh.usesIntIndices)
            assertFiniteWithUnitNormals(braMesh, "blossomBraMesh(size=$size, boost=$boost)")

            val braData = extractFloatSnapshot(braMesh)
            val breastsData = extractFloatSnapshot(scene.blossomBreastsMesh)

            // Verify cups sit strictly ahead of both live breast domes (zero nipple/areola poke-through)
            var maxBreastZ = Float.NEGATIVE_INFINITY
            for (i in 0 until scene.blossomBreastsMesh.vertexCount) {
                val bz = breastsData[i * stride + 2]
                if (bz > maxBreastZ) maxBreastZ = bz
            }
            var maxCupZ = Float.NEGATIVE_INFINITY
            var minBandMatClear = Float.POSITIVE_INFINITY
            var minVisibleBandSdf = Float.POSITIVE_INFINITY
            var visibleBandVerts = 0
            var minStrapMatClear = Float.POSITIVE_INFINITY

            for (i in 0 until braMesh.vertexCount) {
                val b = i * stride
                val px = braData[b]; val py = braData[b + 1]; val pz = braData[b + 2]
                val part = braData[b + 9]
                val matClear = pz - BlossomBodyBuilder.mattressSurfaceZ(py)
                if (part < 0.5f) {
                    if (pz > maxCupZ) maxCupZ = pz
                } else if (abs(part - BlossomBraBuilder.PART_BAND) < 0.1f) {
                    minBandMatClear = min(minBandMatClear, matClear)
                    if (matClear > 0.08f) {
                        visibleBandVerts++
                        minVisibleBandSdf = min(minVisibleBandSdf, BlossomSdfBodyBuilder.evaluateTorsoChestSdf(px, py, pz))
                    }
                } else if (abs(part - BlossomBraBuilder.PART_STRAP) < 0.1f) {
                    minStrapMatClear = min(minStrapMatClear, matClear)
                }
            }

            assertTrue(
                "Bra cup peak Z ($maxCupZ) must clear live breast/nipple apex Z ($maxBreastZ) at size=$size, boost=$boost",
                maxCupZ >= maxBreastZ + 0.015f
            )
            assertTrue("Must check visible anterior/lateral band vertices (got $visibleBandVerts)", visibleBandVerts >= 300)
            assertTrue(
                "Visible bra band must stay cleanly outside ribcage SDF (minSdf=$minVisibleBandSdf >= 0.015f) at size=$size",
                minVisibleBandSdf >= 0.015f
            )
            assertTrue(
                "Bra band must stay above mattress (minClear=$minBandMatClear >= 0.002f) at size=$size",
                minBandMatClear >= 0.002f
            )
            assertTrue(
                "Bra shoulder straps must stay above mattress (minClear=$minStrapMatClear >= 0.014f) at size=$size",
                minStrapMatClear >= 0.014f
            )
        }

        // Switching to vulva-only mode or toggling showBra OFF clears the bra mesh cleanly
        scene.update(VulvaDeformationState(showBra = true), includeLithotomyBody = false)
        assertTrue("blossomBraMeshes must be empty in vulva-only mode", scene.blossomBraMeshes.isEmpty())

        scene.update(VulvaDeformationState(betaV84CraniofacialSdf = true, showBra = false), includeLithotomyBody = true)
        assertTrue("blossomBraMeshes must clear when showBra is toggled back OFF", scene.blossomBraMeshes.isEmpty())
    }
}
// AI Studio sync refresh 2026-12-22
