package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ui.components.FootDrag
import com.example.ui.components.resolveFootDrag
import com.example.ui.components.AllFoursSupport
import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.AstraOptions
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomButtPlugBuilder
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomAllFoursTest {

    // Samples from the posterior skin in posed coordinates before the vertex shader.
    private fun depth(x: Float, y: Float, z: Float): Float {
        val p = AllFoursPelvis.surface(x, y, z)
        return -p[1]*BlossomBodyBuilder.ALL_FOURS_FWD_Y - p[2]*BlossomBodyBuilder.ALL_FOURS_FWD_Z
    }

    private fun astraPose() = VulvaDeformationState(
        allFoursMode = true, astra = AstraOptions.ALL,
        betaRealismHipThighSwing = true, betaRealismFullFrontThigh = true,
        betaRealismProximalMedialThighVolume = true, betaRealismProximalMedialThighVolumeStrength = 0.75f,
        betaRealismProximalMedialSuperiorReach = 0.10f, betaRealismProximalMedialFemoralInfluence = 0.20f,
        betaRealismSdfThighOwnership = true, betaRealismCleanSdfThighRing = true,
        betaRealismGlutealFemoralContinuity = true, betaRealismInferomedialGlutealCoupling = true,
        betaRealismPelvicSeamContinuity = true, betaRealismInferiorGlutealReconcile = true,
        betaRealismCoreMaskSmoothAndGluteCurve = true, betaRealismPerinealProportion = true,
        betaRealismKneeDeformationCorrection = true, betaRealismJointVolumePreservation = true,
        betaRealismInferomedialGlutealVolume = true, betaRealismDistributedGlutealVolume = true
    )

    @Test
    fun upperThighTapersGraduallyAcrossStances() {
        val scene = VulvaAnatomySceneMesh()
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        for (tucked in listOf(false, true)) for (spread in listOf(-0.38f, 0f, 0.55f)) {
            scene.update(astraPose().copy(toesTucked = tucked, leftLegSpread = spread,
                rightLegSpread = spread), includeLithotomyBody = true)
            val mesh = scene.blossomBodyMesh
            val v = mesh.vertexBuffer
            val upper = mutableListOf<Float>()
            val middle = mutableListOf<Float>()
            val lower = mutableListOf<Float>()
            for (i in 0 until mesh.vertexCount) {
                val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                if (v[k] <= 0f) continue
                val p = AllFoursPelvis.surface(v[k], v[k+1], v[k+2], spread, spread)
                val depth = -c*p[1] + s*p[2]
                // The same plane also cuts through the arms.
                if (depth !in -1.2f..2.3f) continue
                val height = -s*p[1] - c*p[2]
                if (abs(height + 0.85f) < 0.06f) upper.add(depth)
                if (abs(height + 1.75f) < 0.06f) middle.add(depth)
                if (abs(height + 2.32f) < 0.06f) lower.add(depth)
            }
            // The silhouette center should stay within ten degrees of vertical
            // in side view even as the knees spread laterally.
            val drift = (lower.max() + lower.min() - upper.max() - upper.min()) * 0.5f
            assertTrue("Thigh drift $drift at $spread, tucked=$tucked", abs(drift) < 0.26f)
            val thickness = upper.max() - upper.min()
            val taper = thickness - (middle.max() - middle.min())
            assertTrue("Upper thigh $thickness at $spread, tucked=$tucked", thickness in 1.7f..2.2f)
            assertTrue("Abrupt taper $taper at $spread, tucked=$tucked", taper in 0.10f..0.40f)
        }
    }

    @Test
    fun closedLegsKeepAContinuousInnerThighContour() {
        val scene = VulvaAnatomySceneMesh()
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        val closed = BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD
        val sections = floatArrayOf(-0.55f, -0.78f, -1f, -1.2f, -1.42f, -1.64f, -1.86f, -2.08f)
        for (tucked in listOf(false, true)) {
            scene.update(astraPose().copy(toesTucked = tucked, leftLegSpread = closed,
                rightLegSpread = closed), includeLithotomyBody = true)
            val inner = Array(2) { FloatArray(sections.size) { Float.POSITIVE_INFINITY } }
            for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
                val v = mesh.vertexBuffer
                for (i in 0 until mesh.vertexCount) {
                    val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                    val p = AllFoursPelvis.surface(v[k], v[k+1], v[k+2], closed, closed)
                    // Sample the inside wall, excluding the rear silhouette.
                    val depth = -c*p[1] + s*p[2]
                    if (depth !in 0.15f..0.92f) continue
                    val height = -s*p[1] - c*p[2]
                    val row = inner[if (p[0] < 0f) 0 else 1]
                    for (j in sections.indices) if (abs(height - sections[j]) < 0.08f) {
                        row[j] = minOf(row[j], abs(p[0]))
                    }
                }
            }
            for (row in inner) {
                assertTrue("Closed thigh cutout, tucked=$tucked: ${row.contentToString()}",
                    row.all { it.isFinite() && it > 0f } && row.max() - row.min() < 0.11f)
            }
        }
    }

    @Test
    fun openLegsLeaveNoChannelInFrontOfTheVulva() {
        // The groin creases open into a V toward the vulva instead of two parallel
        // thigh walls hanging down beside a narrow mons strip.
        val scene = VulvaAnatomySceneMesh()
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        for (tucked in listOf(false, true)) {
            val state = astraPose().copy(toesTucked = tucked)
            scene.update(state, includeLithotomyBody = true)
            val lowest = FloatArray(2) { Float.POSITIVE_INFINITY }
            for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
                val v = mesh.vertexBuffer
                for (i in 0 until mesh.vertexCount) {
                    val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                    val p = AllFoursPelvis.surface(v[k], v[k+1], v[k+2], state.leftLegSpread, state.rightLegSpread)
                    val depth = -c*p[1] + s*p[2]
                    if (abs(abs(p[0]) - 0.2f) > 0.03f || depth !in 0.42f..0.63f) continue
                    val side = if (p[0] < 0f) 0 else 1
                    lowest[side] = minOf(lowest[side], -s*p[1] - c*p[2])
                }
            }
            assertTrue("Groin channel, tucked=$tucked: ${lowest.contentToString()}",
                lowest.all { it.isFinite() && it > -0.85f })
        }
    }

    @Test
    fun allFoursHasBroadHipCrestsAndContinuousBackAndThighProfiles() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(astraPose(), includeLithotomyBody = true)

        // Compare at matched heights AFTER deformation. A fixed pair of input
        // vertices can end up on the outer crest instead of at the join.
        data class Point(val x: Float, val depth: Float, val height: Float)
        val points = mutableListOf<Point>()
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        // An isolated normal pointing along the torso makes a dark spot on the front hip.
        val skin = scene.blossomBodyMesh
        var hipSamples = 0
        for (v in 0 until skin.vertexCount) {
            val k = v * DynamicGlMesh.FLOATS_PER_VERTEX
            val data = skin.vertexBuffer
            val d = -c * data[k+1] + s * data[k+2]
            val h = -s * data[k+1] - c * data[k+2]
            if (abs(data[k]) in 0.85f..1.40f && d in -1.25f..-1.02f && h in -0.42f..-0.10f) {
                hipSamples++
                assertTrue("Sideways normal at hip vertex $v", data[k+5] > 0.32f)
            }
        }
        assertTrue(hipSamples > 20)
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
            val v = mesh.vertexBuffer
            for (i in 0 until mesh.vertexCount) {
                val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                val p = AllFoursPelvis.surface(v[k], v[k+1], v[k+2])
                points.add(Point(p[0], -c*p[1]+s*p[2], -s*p[1]-c*p[2]))
            }
        }
        fun profile(x: Float, height: Float) = points.asSequence()
            .filter { abs(it.x-x) < 0.06f && abs(it.height-height) < 0.068f }
            .maxOf { it.depth }

        for (side in listOf(-1f, 1f)) {
            for (height in listOf(0f, 0.25f, 0.5f, 0.72f, 0.92f)) {
                val row = (3..24).map { profile(side*0.05f*it, height) }
                val join = row.take(10)
                assertTrue("Raised rim at $height", join.indices.all { i ->
                    join[i] >= join.take(i+1).max() - 0.03f
                })
                assertTrue("Step at $height", join.zipWithNext().all { (a,b) -> b-a < 0.11f })
                assertTrue("Recess at $height", row[6]-row.first() in -0.03f..0.20f)
                assertTrue("Crest too close to center at $height", row.drop(10).max() > join.max())
            }
            val medial = profile(side*0.47f, -1.34f)
            val posterior = profile(side*0.99f, -1.34f)
            assertTrue("Thigh lost its rounded section", posterior - medial in 0.15f..0.45f)
        }
        fun back(depth: Float) = points.asSequence()
            .filter { abs(it.x) < 0.25f && abs(it.depth-depth) < 0.08f }
            .maxOf { it.height }
        val spine = listOf(-2.2f, -1.6f, -1.25f, -0.8f, -0.4f, 0f).map(::back)
        assertTrue("Dip above pelvis", spine.zipWithNext().all { (a,b) -> b >= a-0.05f })

        // A monotone profile can still have a shelf. Check the change in
        // slope across the waist at the spine and on both sides of it. The
        // lumbar sway bends every section evenly by about 0.02 at this step;
        // a kink sharper than about 14 degrees still fails.
        for (offset in listOf(0f, 0.5f, 0.8f)) {
            val heights = (0..11).map { step ->
                val depth = -3.4f + 0.2f*step
                points.asSequence()
                    .filter { abs(abs(it.x)-offset) < 0.10f && abs(it.depth-depth) < 0.08f }
                    .maxOf { it.height }
            }
            for (i in 1 until heights.lastIndex) {
                val change = heights[i-1] - 2f*heights[i] + heights[i+1]
                assertTrue("Back ridge at offset $offset, section $i", abs(change) < 0.05f)
            }
        }
    }

    @Test
    fun upperHipSectionsRiseAcrossTheJoin() {
        // Two sagittal sections sampled on the tucked pose. The old mapping
        // compressed 0.20 of travel to <0.01 of rise even with a positive
        // Jacobian, leaving a horizontal ledge visible at grazing angles.
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        for (side in listOf(-1f, 1f)) {
            fun section(x: Float, z0: Float, z1: Float) {
                val a = AllFoursPelvis.surface(side*x, -0.90f, z0)
                val b = AllFoursPelvis.surface(side*x, -1.10f, z1)
                val rise = -s*(b[1]-a[1]) - c*(b[2]-a[2])
                val run = -c*(b[1]-a[1]) + s*(b[2]-a[2])
                assertTrue("Shelf at x=$x, rise=$rise run=$run", rise > 0.05f && rise > abs(run))
            }
            section(0.40f, 0.00f, 0.12f)
            section(0.58f, 0.30f, 0.36f)
        }
    }

    @Test
    fun raisedHipHasARoundedProfileInsteadOfAFlatThighWall() {
        for (side in listOf(-1f, 1f)) {
            val crest = depth(0.85f*side, -1.20f, 0.20f)
            val thigh = depth(0.85f*side, -0.75f, 1.70f)
            val back = depth(0.88f*side, -0.80f, -0.78f)
            assertTrue(crest - thigh in 0.20f..0.65f)
            assertTrue(crest - back in 0.35f..0.90f)
            val inner = AllFoursPelvis.surface(0.45f*side, -0.60f, 0.55f)
            assertTrue(inner[0]*side in 0.23f..0.38f)
        }
    }

    @Test
    fun rearSurfacePreservesOrientationAndFollowsTheCanalMount() {
        val p = AllFoursPelvis
        val center = p.surface(0f, -0.21f, -0.10f)
        assertEquals(p.mountY(-0.21f, -0.10f), center[1], 1e-6f)
        assertEquals(p.mountZ(-0.21f, -0.10f), center[2], 1e-6f)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_FWD_Y,
            p.mountY(p.axisY, p.axisZ) - p.mountY(0f, 0f), 1e-6f)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_FWD_Z,
            p.mountZ(p.axisY, p.axisZ) - p.mountZ(0f, 0f), 1e-6f)

        // At fixed X the signed area must stay positive across both thigh roots.
        for (ix in 0..20) for (iy in -22..14) for (iz in -14..23) {
            val x = ix * 0.1f
            val y = iy * 0.1f
            val z = iz * 0.1f
            val v = p.surface(x, y, z)
            val u = p.surface(x, y + 0.001f, z)
            val w = p.surface(x, y, z + 0.001f)
            val area = (u[1]-v[1])*(w[2]-v[2]) - (u[2]-v[2])*(w[1]-v[1])
            assertTrue("Fold at $x $y $z", area > 1e-7f)

            // A lateral displacement can still reverse the mapping even if
            // every individual YZ section keeps its orientation.
            val r = p.surface(x + 0.001f, y, z)
            val crossY = (u[2]-v[2])*(w[0]-v[0]) - (u[0]-v[0])*(w[2]-v[2])
            val crossZ = (u[0]-v[0])*(w[1]-v[1]) - (u[1]-v[1])*(w[0]-v[0])
            val volume = (r[0]-v[0])*area + (r[1]-v[1])*crossY + (r[2]-v[2])*crossZ
            assertTrue("Lateral fold at $x $y $z", volume > 0f)
        }
    }

    private fun dist(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val dz = bz - az
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    @Test
    fun allFoursTableBasisIsExactOrthonormal() {
        val upLen = sqrt(
            BlossomBodyBuilder.ALL_FOURS_UP_Y * BlossomBodyBuilder.ALL_FOURS_UP_Y +
                BlossomBodyBuilder.ALL_FOURS_UP_Z * BlossomBodyBuilder.ALL_FOURS_UP_Z
        )
        val fwdLen = sqrt(
            BlossomBodyBuilder.ALL_FOURS_FWD_Y * BlossomBodyBuilder.ALL_FOURS_FWD_Y +
                BlossomBodyBuilder.ALL_FOURS_FWD_Z * BlossomBodyBuilder.ALL_FOURS_FWD_Z
        )
        val dot = BlossomBodyBuilder.ALL_FOURS_UP_Y * BlossomBodyBuilder.ALL_FOURS_FWD_Y +
            BlossomBodyBuilder.ALL_FOURS_UP_Z * BlossomBodyBuilder.ALL_FOURS_FWD_Z

        assertEquals(1f, upLen, 1e-4f)
        assertEquals(1f, fwdLen, 1e-4f)
        assertEquals(0f, dot, 1e-4f)
        // Table plane slope matches tangent: z(y + fwdY) - z(y) == fwdZ
        val z0 = BlossomBodyBuilder.allFoursTableSurfaceZ(0f)
        val z1 = BlossomBodyBuilder.allFoursTableSurfaceZ(BlossomBodyBuilder.ALL_FOURS_FWD_Y)
        assertEquals(BlossomBodyBuilder.ALL_FOURS_FWD_Z, z1 - z0, 1e-4f)
    }

    @Test
    fun allFoursLegsPreserveBoneLengthsStayOnTableAndRespondToSpread() {
        val restPair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f,
            rightSpread = 0f,
            leftKneeShift = 0f,
            rightKneeShift = 0f,
            allFoursMode = true
        )
        assertTrue(restPair.isAllFours)
        assertTrue(restPair.left.isAllFours)
        assertTrue(restPair.right.isAllFours)

        for (sol in listOf(restPair.left, restPair.right)) {
            val femurLen = dist(sol.hip.x, sol.hip.y, sol.hip.z, sol.knee.x, sol.knee.y, sol.knee.z)
            val shinLen = dist(sol.knee.x, sol.knee.y, sol.knee.z, sol.ankle.x, sol.ankle.y, sol.ankle.z)
            assertEquals("Femur length drift in all fours", sol.femurLength, femurLen, 0.02f)
            assertEquals("Shin length drift in all fours", sol.shinLength, shinLen, 0.02f)

            // Knee and ankle rest flush above the table (Z < tableSurfaceZ because -Z is UP in all fours)
            val tableKneeZ = BlossomBodyBuilder.allFoursTableSurfaceZ(sol.knee.y)
            val tableAnkleZ = BlossomBodyBuilder.allFoursTableSurfaceZ(sol.ankle.y)
            assertTrue("Knee should sit near table surface", abs(sol.knee.z - (tableKneeZ - 0.42f)) < 0.15f)
            assertTrue("Ankle should sit near table surface", abs(sol.ankle.z - (tableAnkleZ - 0.18f)) < 0.15f)
            assertTrue("Ankle must extend behind knee (toward -Y)", sol.ankle.y < sol.knee.y - 2.0f)
        }

        val narrow = BlossomLegIkRig.solveLegPairIk(
            leftSpread = -1f, // beyond clamp; must clamp safely without crossing midline
            rightSpread = -1f,
            leftKneeShift = 0f,
            rightKneeShift = 0f,
            allFoursMode = true
        )
        val wide = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 1f,
            rightSpread = 1f,
            leftKneeShift = 0f,
            rightKneeShift = 0f,
            allFoursMode = true
        )
        assertTrue("Left knee must stay strictly on left side (x < -0.5)", narrow.left.knee.x < -0.5f)
        assertTrue("Right knee must stay strictly on right side (x > 0.5)", narrow.right.knee.x > 0.5f)
        assertTrue("Wide stance widens knees beyond rest", abs(wide.left.knee.x) > abs(restPair.left.knee.x) + 0.25f)
        assertTrue("Narrow stance narrows knees inside rest", abs(narrow.left.knee.x) < abs(restPair.left.knee.x) - 0.15f)
    }

    @Test
    fun asymmetricKneesGainTravelAndStayOnTable() {
        for (full in listOf(false, true)) {
            val pair = BlossomLegIkRig.solveLegPairIk(-1f, 1f, 0f, 0f,
                allFoursMode = true, useFullFrontThigh = full)
            assertEquals(1.11f, pair.right.knee.x + pair.left.knee.x, 0.01f)
            for (leg in listOf(pair.left, pair.right)) {
                val gap = BlossomBodyBuilder.allFoursTableSurfaceZ(leg.knee.y) - leg.knee.z
                assertEquals(0.36f, gap * BlossomBodyBuilder.ALL_FOURS_FWD_Y, 0.002f)
                val length = if (full) BlossomLegIkRig.FEMUR_LENGTH_FULL else BlossomLegIkRig.FEMUR_LENGTH_UPPER
                assertEquals(length, (leg.knee - leg.hip).len(), 0.002f)
            }
        }
    }

    @Test
    fun sideViewPicksBothSupportArmsAndFeet() {
        for (side in listOf(-1f, 1f)) for (tucked in listOf(false, true)) {
            val level = if (tucked) -1f else 1f
            val deform = VulvaDeformationState(allFoursMode = true, supportLevel = level, toesTucked = tucked)
            val cam = VulvaCamera3D(yawDeg = -side * 78f, pitchDeg = 10f, zoom = 0.10f,
                targetY = 0f, targetZ = 1f, allFours = true)
            val projector = BlossomCameraProjector(cam, 1f, level, tucked)
            fun hit(p: BlossomArmIkRig.Vec3) = BlossomTouchHitResolver.resolveTouchZone(
                projector.projectUnclamped(p.x, p.y, p.z)!!.toOffset(), cam, 1f, deform, true)
            val arm = BlossomArmIkRig.solveAllFoursSupportArm(side, supportLevel = level)
            assertEquals(if (side < 0) "LEFT_HAND" else "RIGHT_HAND", hit(arm.elbow).zone.name)
            val pair = BlossomLegIkRig.solveLegPairIk(0f, 0f, 0f, 0f, allFoursMode = true, toesTucked = tucked)
            val leg = if (side < 0f) pair.left else pair.right
            val foot = hit(leg.ankle + leg.poseFoot.axisY * 0.86f)
            assertTrue("Side $side tucked $tucked got $foot", foot.isLowerLegFoot)
            assertTrue(foot.legExtendScreenDir.getDistance() > 0.01f)
        }
    }

    @Test
    fun toyGripsAreHitWhereTheyAreDrawnOnAllFours() {
        // The plug and the canal toys go through the same warp as her body (the tucked-toe lift and
        // the support bend), so the plug's base and a toy's outer end must be hit where they are drawn.
        val aspect = 0.9f
        val scene = VulvaAnatomySceneMesh()
        for (tucked in listOf(false, true)) for (level in listOf(-1f, 0f, 1f)) {
            val state = VulvaDeformationState(allFoursMode = true, toesTucked = tucked, supportLevel = level, showButtPlug = true,
                canalToy = BlossomCanalToyBuilder.PENIS, canalToyInsert = BlossomCanalToyBuilder.PENIS_HOVER)
            scene.update(state, includeLithotomyBody = true)
            val plug = BlossomButtPlugBuilder.publishedAnchor!!
            val toy = BlossomCanalToyBuilder.publishedAnchor!!
            // A low rear view aimed between the two grips.
            val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = -14f, zoom = 0.5f, targetX = 0f,
                targetY = 0.5f * (plug.cy + toy.gripY), targetZ = 0.5f * (plug.cz + toy.gripZ), allFours = true)
            val plain = BlossomCameraProjector(cam, aspect)
            fun drawn(x: Float, y: Float, z: Float): Offset {
                val p = BlossomArmIkRig.Vec3(x, y, z)
                val q = AllFoursSupport.posed(if (tucked) AllFoursSupport.lifted(p) else p, level)
                return plain.projectUnclamped(q.x, q.y, q.z)!!.toOffset()
            }
            // The centre of the screen points that hit, sampled on a grid around where the grip is drawn.
            fun hitCentre(at: Offset, hits: (Offset) -> Boolean): Offset {
                var n = 0
                var sum = Offset.Zero
                for (i in -60..60) for (j in -60..60) {
                    val t = Offset(at.x + i * 0.004f, at.y + j * 0.004f)
                    if (hits(t)) { n++; sum += t }
                }
                assertTrue("No hits near $at, tucked=$tucked, level=$level", n > 0)
                return Offset(sum.x / n, sum.y / n)
            }
            val face = BlossomButtPlugBuilder.BASE_FACE_S
            val base = drawn(plug.cx + plug.nx * face, plug.cy + plug.ny * face, plug.cz + plug.nz * face)
            assertTrue("Plug base off screen at $base", base.x in 0f..1f && base.y in 0f..1f)
            val plugHit = hitCentre(base) { BlossomTouchHitResolver.resolveButtPlugBaseTouch(it, cam, aspect, plug, state) != null }
            assertTrue("Plug base hit area off by ${(plugHit - base).getDistance()}, tucked=$tucked, level=$level",
                (plugHit - base).getDistance() < 0.004f)
            val grip = drawn(toy.gripX, toy.gripY, toy.gripZ)
            assertTrue("Toy grip off screen at $grip", grip.x in 0f..1f && grip.y in 0f..1f)
            val toyHit = hitCentre(grip) { BlossomTouchHitResolver.resolveSpeculumGripTouch(it, cam, aspect, toy, state) != null }
            assertTrue("Toy grip hit area off by ${(toyHit - grip).getDistance()}, tucked=$tucked, level=$level",
                (toyHit - grip).getDistance() < 0.004f)
        }
    }

    @Test
    fun footDragsUseViewDirectionAndIgnoreJitter() {
        fun drag(x: Float, y: Float) = resolveFootDrag(Offset(x,y), Offset(0.02f,-0.2f), 720f, 800f, 12f)
        assertEquals(FootDrag.Tuck, drag(4f,-80f))
        assertEquals(FootDrag.Release, drag(-4f,80f))
        assertEquals(FootDrag.Pending, drag(1f,3f))
        assertEquals(FootDrag.Spread, drag(72f,4f))
    }

    @Test
    fun tuckedStanceHoldsKneesDownAndRaisesHeels() {
        val pair = BlossomLegIkRig.solveLegPairIk(-1f, 1f, 0f, 0f, allFoursMode = true,
            useFullFrontThigh = true, toesTucked = true)
        assertEquals(1.39f, pair.right.knee.x + pair.left.knee.x, 0.01f)
        for (leg in listOf(pair.left, pair.right)) {
            fun gap(p: BlossomArmIkRig.Vec3) =
                (BlossomBodyBuilder.allFoursTableSurfaceZ(p.y) - p.z) * BlossomBodyBuilder.ALL_FOURS_FWD_Y
            assertEquals(0.36f, gap(leg.knee), 0.002f)
            assertEquals(1.12f, gap(leg.ankle), 0.002f)
            assertEquals(0f, gap(leg.ankle + leg.poseFoot.axisY * 1.12f), 0.002f)
            assertEquals(BlossomLegIkRig.SHIN_LENGTH, (leg.ankle - leg.knee).len(), 0.002f)
            assertEquals(gap(leg.hip) + AllFoursSupport.TUCK_LIFT, gap(AllFoursSupport.lifted(leg.hip)), 0.002f)
        }
    }

    @Test
    fun handsAndTuckedToesContactTheTableAtBothSupportLimits() {
        val scene = VulvaAnatomySceneMesh()
        for (level in listOf(1f, -1f, 0f)) {
            scene.update(VulvaDeformationState(allFoursMode = true, astra = AstraOptions.ALL,
                toesTucked = true, supportLevel = level, betaRealismFullFrontThigh = true), includeLithotomyBody = true)
            for (mesh in listOf(scene.blossomHandsMesh, scene.blossomToesMesh, scene.blossomBodyMesh)) {
                var minGap = Float.POSITIVE_INFINITY
                val v = mesh.vertexBuffer
                for (i in 0 until mesh.vertexCount) {
                    val k = i * DynamicGlMesh.FLOATS_PER_VERTEX
                    val point = BlossomArmIkRig.Vec3(v[k], v[k+1], v[k+2])
                    val p = AllFoursSupport.posed(point, level)
                    minGap = minOf(minGap, BlossomBodyBuilder.allFoursTableSurfaceZ(p.y) - p.z)
                }
                assertTrue("Contact gap $minGap at $level", minGap in -0.002f..0.04f)
            }
        }
    }

    @Test
    fun supportTracksTableAndKeepsBothArmsInReach() {
        for (side in listOf(-1f, 1f)) for (level in (-10..10).map { it * 0.1f }) {
            val sol = BlossomArmIkRig.solveAllFoursSupportArm(side, supportLevel = level)
            val shoulder = AllFoursSupport.posed(sol.shoulder, level)
            val elbow = AllFoursSupport.posed(sol.elbow, level)
            val wrist = AllFoursSupport.posed(sol.wrist, level)
            assertEquals(BlossomArmIkRig.UPPER_ARM_LEN, (shoulder - elbow).len(), 0.002f)
            assertEquals(BlossomArmIkRig.FOREARM_LEN, (elbow - wrist).len(), 0.002f)
            assertEquals(BlossomBodyBuilder.allFoursTableSurfaceZ(wrist.y) - 0.125f, wrist.z, 0.005f)
            if (level == -1f) {
                val clearance = BlossomBodyBuilder.allFoursTableSurfaceZ(elbow.y) - elbow.z
                assertTrue("Forearm clearance $clearance", clearance in 0.20f..0.30f)
            }
            if (level == 1f) assertTrue(shoulder.z < sol.shoulder.z - 0.3f)
        }
    }

    @Test
    fun allFoursSupportArmsPreserveBoneLengthsAndPlantPalmsOnTable() {
        for (side in floatArrayOf(-1f, +1f)) {
            val sol = BlossomArmIkRig.solveAllFoursSupportArm(side)
            assertTrue(sol.isAllFours)
            val upperLen = dist(sol.shoulder.x, sol.shoulder.y, sol.shoulder.z, sol.elbow.x, sol.elbow.y, sol.elbow.z)
            val forearmLen = dist(sol.elbow.x, sol.elbow.y, sol.elbow.z, sol.wrist.x, sol.wrist.y, sol.wrist.z)
            assertEquals("Upper arm length drift in all fours", BlossomArmIkRig.UPPER_ARM_LEN, upperLen, 0.02f)
            assertEquals("Forearm length drift in all fours", BlossomArmIkRig.FOREARM_LEN, forearmLen, 0.02f)

            val tableWristZ = BlossomBodyBuilder.allFoursTableSurfaceZ(sol.wrist.y)
            assertTrue("Wrist should sit right above table", abs(sol.wrist.z - (tableWristZ - 0.125f)) < 0.05f)
            // Elbow bends backward toward hips (elbow.y < shoulder.y and elbow.y < wrist.y)
            assertTrue("Elbow should point back toward hips", sol.elbow.y < sol.shoulder.y && sol.elbow.y < sol.wrist.y)
            // Fingers point forward along table (+Y) and dorsal hand faces UP (-Z)
            assertTrue("Fingers should point forward along table", sol.poseHand.axisY.y > 0.85f)
            assertTrue("Dorsal hand should face upward (-Z)", sol.poseHand.axisZ.z < -0.85f)
        }
    }

    @Test
    fun allFoursExamCameraProjectsVulvaUpsideDownAndMapsDragsIntuitively() {
        val examCam = VulvaCamera3D(
            yawDeg = 0f,
            pitchDeg = -24f,
            zoom = 0.88f,
            targetY = -0.18f,
            targetZ = 0.04f,
            allFours = true
        )
        val projector = BlossomCameraProjector(examCam, aspect = 0.9f)
        val deform = VulvaDeformationState(allFoursMode = true)

        val perineumPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_perineum", deform)
        val introitusPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_introitus", deform)
        val hoodPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_hood", deform)
        val monsPt = VulvaAnatomySceneMesh.computeLandmark3D("ext_mons", deform)

        val sPerineum = projector.projectUnclamped(perineumPt[0], perineumPt[1], perineumPt[2])
        val sIntroitus = projector.projectUnclamped(introitusPt[0], introitusPt[1], introitusPt[2])
        val sHood = projector.projectUnclamped(hoodPt[0], hoodPt[1], hoodPt[2])
        val sMons = projector.projectUnclamped(monsPt[0], monsPt[1], monsPt[2])

        assertNotNull(sPerineum)
        assertNotNull(sIntroitus)
        assertNotNull(sHood)
        assertNotNull(sMons)
        // Screen Y increases downward: Perineum/Anus MUST be above Introitus, above Clitoral Hood, above Mons (upside down!)
        assertTrue("Perineum should appear above introitus in All Fours (periY=${sPerineum!!.y}, introY=${sIntroitus!!.y})", sPerineum.y < sIntroitus.y)
        assertTrue("Introitus should appear above clitoral hood in All Fours (introY=${sIntroitus.y}, hoodY=${sHood!!.y})", sIntroitus.y < sHood.y)
        assertTrue("Clitoral hood should appear above mons pubis in All Fours (hoodY=${sHood.y}, monsY=${sMons!!.y})", sHood.y < sMons.y)

        // Vulva touch frame should automatically invert drag directions cleanly:
        // dragging screen-down (+dy) over the upside-down clitoral hood -> negative local dyNorm -> positive dHood!
        val vFrame = BlossomTouchHitResolver.buildProjectedVulvaFrame(projector, deform)
        assertNotNull(vFrame)
        val downwardDragLocal = vFrame!!.screenDeltaToLocalDelta(0f, +0.10f)
        assertTrue(
            "Dragging downward on upside-down clitoral hood should produce negative local dyNorm (retract hood), got ${downwardDragLocal.y}",
            downwardDragLocal.y < -0.05f
        )
        // Dragging outward toward screen-right (+dx) on screen-right side (local x < 0.5) -> negative dxNorm -> positive pull on leftOuter
        val rightwardDragLocal = vFrame.screenDeltaToLocalDelta(+0.10f, 0f)
        assertTrue(
            "Dragging screen-right in rear view should map to negative local dxNorm, got ${rightwardDragLocal.x}",
            rightwardDragLocal.x < -0.05f
        )
    }

    @Test
    fun sceneMeshUpdatesCleanlyInAllFoursAndRestoresSupineBitIdentically() {
        val scene = VulvaAnatomySceneMesh()
        val supineState = VulvaDeformationState(allFoursMode = false, astra = AstraOptions(unloadAllFours = true))
        scene.update(supineState, includeLithotomyBody = true)
        val supineDrape = scene.blossomDrapeMeshes.first()
        val supineBodySnapshot = scene.blossomBodyMesh.vertexData.copyOf()

        // Switch to All Fours with active vulva spread, hood lift, items, and bra
        val allFoursState = supineState.copy(
            leftOuter = 0.55f,
            rightOuter = 0.55f,
            leftInner = 0.60f,
            rightInner = 0.60f,
            hoodRetract = 0.45f,
            leftLegSpread = 0.30f,
            rightLegSpread = 0.30f,
            showButtPlug = true,
            canalToy = BlossomCanalToyBuilder.VIBRATOR,
            canalToyInsert = 0.65f,
            showBra = true,
            allFoursMode = true
        )
        scene.update(allFoursState, includeLithotomyBody = true)

        assertFalse("Exam cushion should swap to all-fours table mesh", scene.blossomDrapeMeshes.first() === supineDrape)
        assertAllVerticesFinite("blossomBodyMesh", scene.blossomBodyMesh)
        assertAllVerticesFinite("blossomBreastsMesh", scene.blossomBreastsMesh)
        assertAllVerticesFinite("allFoursTableMesh", scene.blossomDrapeMeshes.first())

        // Switch back to supine and confirm drape swaps back cleanly and mesh remains finite
        scene.update(supineState, includeLithotomyBody = true)
        assertSame("Switching back to supine should restore original exam cushion", supineDrape, scene.blossomDrapeMeshes.first())
        assertEquals(supineBodySnapshot.size, scene.blossomBodyMesh.vertexData.size)
        var maxDiff = 0f
        for (i in supineBodySnapshot.indices) {
            val d = abs(supineBodySnapshot[i] - scene.blossomBodyMesh.vertexData[i])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue("Supine body mesh should restore cleanly after All Fours round-trip (maxDiff=$maxDiff)", maxDiff < 1e-4f)
    }

    @Test
    fun mattressReleaseRestoresPosteriorDepthOnlyOffTheTable() {
        val scene = VulvaAnatomySceneMesh()
        val mesh = scene.blossomBodyMesh
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val supine = VulvaDeformationState()
        val legacy = supine.copy(allFoursMode = true)
        val released = legacy.copy(astra = AstraOptions(unloadAllFours = true))
        fun snapshot(state: VulvaDeformationState): FloatArray {
            scene.update(state, includeLithotomyBody = true)
            return mesh.vertexData.copyOf()
        }
        val original = snapshot(supine)
        assertTrue(original.contentEquals(snapshot(supine.copy(astra = released.astra))))
        val compressed = snapshot(legacy)
        val free = snapshot(released)
        assertAllVerticesFinite("unloaded", mesh)
        var hips = 0
        var back = 0
        var peak = 0f
        for (i in original.indices step stride) {
            val y = original[i + 1]
            val dz = compressed[i + 2] - free[i + 2]
            if (abs(original[i]) < 1.3f && dz > 0.025f) {
                if (y in -0.95f..0.15f) hips++
                if (y in 0.3f..4.5f) back++
            }
            peak = maxOf(peak, abs(dz))
        }
        val stats = "hip vertices=$hips, back vertices=$back, peak depth change=$peak"
        println(stats)
        assertTrue(stats, hips > 30 && back > 30 && peak < 0.5f)
        assertTrue("switch off restores legacy pose", compressed.contentEquals(snapshot(legacy)))
        assertTrue("switch on is repeatable", free.contentEquals(snapshot(released)))
        assertTrue("return to On Back", original.contentEquals(snapshot(supine)))
    }

    @Test
    fun allFoursSingleBreastDragDoesNotAccumulateOrGrowGeometry() {
        val scene = VulvaAnatomySceneMesh()
        val baseAllFours = VulvaDeformationState(allFoursMode = true)
        scene.update(baseAllFours, includeLithotomyBody = true)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val totalVerts = scene.blossomBreastsMesh.vertexCount
        val halfVerts = totalVerts / 2
        val initialBreasts = scene.blossomBreastsMesh.vertexData.copyOf()

        // Drag ONLY the left breast across 40 consecutive frames; right breast MUST stay completely unchanged!
        for (step in 1..40) {
            val sx = (step / 40f) * 0.85f
            val sy = -(step / 40f) * 0.45f
            scene.update(
                baseAllFours.copy(leftBreastX = sx, leftBreastY = sy),
                includeLithotomyBody = true
            )
            val data = scene.blossomBreastsMesh.vertexData
            for (v in halfVerts until totalVerts) {
                val o = v * stride
                for (c in 0..2) {
                    val diff = abs(data[o + c] - initialBreasts[o + c])
                    assertTrue(
                        "Untouched right breast vertex $v coord $c drifted by $diff at step $step (runaway growth bug!)",
                        diff < 1e-5f
                    )
                }
            }
        }

        // Release back to (0, 0) and drag ONLY the right breast for 40 frames; left breast MUST stay unchanged!
        scene.update(baseAllFours, includeLithotomyBody = true)
        val afterLeftRelease = scene.blossomBreastsMesh.vertexData.copyOf()
        var maxReleaseDiff = 0f
        for (v in 0 until totalVerts) {
            val o = v * stride
            for (c in 0..2) {
                val d = abs(afterLeftRelease[o + c] - initialBreasts[o + c])
                if (d > maxReleaseDiff) maxReleaseDiff = d
            }
        }
        assertTrue("Breasts should return exactly to rest after drag release (maxDiff=$maxReleaseDiff)", maxReleaseDiff < 1e-4f)

        for (step in 1..40) {
            val sx = -(step / 40f) * 0.85f
            val sy = (step / 40f) * 0.45f
            scene.update(
                baseAllFours.copy(rightBreastX = sx, rightBreastY = sy),
                includeLithotomyBody = true
            )
            val data = scene.blossomBreastsMesh.vertexData
            for (v in 0 until halfVerts) {
                val o = v * stride
                for (c in 0..2) {
                    val diff = abs(data[o + c] - initialBreasts[o + c])
                    assertTrue(
                        "Untouched left breast vertex $v coord $c drifted by $diff at step $step (runaway growth bug!)",
                        diff < 1e-5f
                    )
                }
            }
        }
    }

    @Test
    fun allFoursHasSmoothBellyRoundedFrontUpperThighAndNoBackShelf() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(
            VulvaDeformationState(
                allFoursMode = true,
                astra = AstraOptions.ALL,
                betaRealismHipThighSwing = true,
                betaRealismFullFrontThigh = true,
                betaRealismProximalMedialThighVolume = true,
                betaRealismProximalMedialThighVolumeStrength = 0.75f,
                betaRealismProximalMedialSuperiorReach = 0.10f,
                betaRealismProximalMedialFemoralInfluence = 0.20f,
                betaRealismSdfThighOwnership = true,
                betaRealismCleanSdfThighRing = true,
                betaRealismGlutealFemoralContinuity = true,
                betaRealismInferomedialGlutealCoupling = true,
                betaRealismPelvicSeamContinuity = true,
                betaRealismInferiorGlutealReconcile = true,
                betaRealismCoreMaskSmoothAndGluteCurve = true,
                betaRealismPerinealProportion = true,
                betaRealismKneeDeformationCorrection = true,
                betaRealismJointVolumePreservation = true,
                betaRealismInferomedialGlutealVolume = true,
                betaRealismDistributedGlutealVolume = true
            ),
            includeLithotomyBody = true
        )

        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val body = scene.blossomBodyMesh.vertexData
        val bodyVc = scene.blossomBodyMesh.vertexCount

        // 1. No hanging pouch beneath the belly button: midline ventral belly height stays >= -0.60
        //    across d in -2.0..+1.5 without drooping below the upper abdomen.
        var minMidlineBellyH = 99f
        for (mesh in listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh)) {
            val vd = mesh.vertexData
            for (v in 0 until mesh.vertexCount) {
                val k = v * stride
                val p = AllFoursPelvis.surface(vd[k], vd[k + 1], vd[k + 2])
                val d = -c * p[1] + s * p[2]
                val h = -s * p[1] - c * p[2]
                if (abs(p[0]) < 0.18f && d in -2.0f..1.5f && h < minMidlineBellyH) {
                    minMidlineBellyH = h
                }
            }
        }
        assertTrue(
            "Midline belly below navel should not form a drooping pouch (minH=$minMidlineBellyH)",
            minMidlineBellyH > -0.60f
        )

        // 2. Front-upper-thigh stays rounded and is not crushed flat posteriorly by AllFoursPelvis
        for (hTarget in listOf(-0.60f, -1.00f, -1.40f)) {
            var minFrontD = 99f
            var minRawD = 99f
            for (v in 0 until bodyVc) {
                val k = v * stride
                val x = body[k]; val y = body[k + 1]; val z = body[k + 2]
                if (y >= 2.0f || x !in 0.85f..1.25f) continue
                val p = AllFoursPelvis.surface(x, y, z)
                val h = -s * p[1] - c * p[2]
                if (abs(h - hTarget) < 0.08f) {
                    val d = -c * p[1] + s * p[2]
                    if (d < minFrontD) minFrontD = d
                }
                val h0 = -s * y - c * z
                if (abs(h0 - hTarget) < 0.08f) {
                    val d0 = -c * y + s * z
                    if (d0 < minRawD) minRawD = d0
                }
            }
            assertTrue(
                "Front-upper-thigh at h=$hTarget should stay within 0.08 of raw rounded thigh (af=$minFrontD, raw=$minRawD)",
                abs(minFrontD - minRawD) < 0.08f
            )
        }

        // 3. Smooth dorsal back contour with no raised thoracic/lumbar shelf
        fun midlineBackH(yTarget: Float): Float {
            var maxH = -99f
            for (v in 0 until bodyVc) {
                val k = v * stride
                val x = body[k]; val y = body[k + 1]; val z = body[k + 2]
                if (abs(x) < 0.22f && abs(y - yTarget) < 0.10f) {
                    val p = AllFoursPelvis.surface(x, y, z)
                    val h = -s * p[1] - c * p[2]
                    if (h > maxH) maxH = h
                }
            }
            return maxH
        }
        // The lumbar sway leaves a hollow between the pelvis and the shoulder
        // blades. The back must climb out of it gradually, without a step or hump.
        val profile = (0..12).map { midlineBackH(1.20f + 0.20f*it) }
        val waistH = midlineBackH(2.60f)
        val upperBackH = profile.last()
        val lumbarH = profile.first()
        assertTrue(
            "Upper back should not protrude as a shelf above the waist (upper=$upperBackH, waist=$waistH)",
            upperBackH - waistH < 0.30f
        )
        assertTrue(
            "Lumbar back should rise smoothly without an unloaded hump (lumbar=$lumbarH, waist=$waistH)",
            lumbarH - waistH in -0.05f..0.22f
        )
        for (i in 1 until profile.lastIndex) {
            assertTrue("Back step at section $i", abs(profile[i] - profile[i-1]) < 0.10f)
            assertTrue("Back kink at section $i", abs(profile[i-1] - 2f*profile[i] + profile[i+1]) < 0.05f)
        }
    }

    @Test
    fun examSheetIsOpaqueFromAboveAndNearlyTransparentFromBelow() {
        val afTableY = 1.5f
        val afSurfaceZ = BlossomBodyBuilder.allFoursTableSurfaceZ(afTableY)
        // Above All Fours table (toward -Z): fully opaque
        assertEquals(1.0f, com.example.ui.components.VulvaGlTextureView.computeDrapeOpacity(0f, afTableY, afSurfaceZ - 1.5f, allFoursMode = true), 1e-4f)
        // Beneath All Fours table (toward +Z): almost completely transparent
        val afBelow = com.example.ui.components.VulvaGlTextureView.computeDrapeOpacity(0f, afTableY, afSurfaceZ + 1.5f, allFoursMode = true)
        assertTrue("All Fours sheet from below should be nearly transparent (got $afBelow)", afBelow <= 0.10f)

        val supTableY = 0.5f
        val supSurfaceZ = BlossomBodyBuilder.mattressSurfaceZ(supTableY)
        // Above Supine table (+Z): fully opaque
        assertEquals(1.0f, com.example.ui.components.VulvaGlTextureView.computeDrapeOpacity(0f, supTableY, supSurfaceZ + 1.5f, allFoursMode = false), 1e-4f)
        // Beneath Supine table (-Z): almost completely transparent
        val supBelow = com.example.ui.components.VulvaGlTextureView.computeDrapeOpacity(0f, supTableY, supSurfaceZ - 1.5f, allFoursMode = false)
        assertTrue("Supine sheet from below should be nearly transparent (got $supBelow)", supBelow <= 0.10f)

        // Confirm fragment shader consumes uDrapeAlpha cleanly
        val fs = com.example.ui.components.VulvaGlTextureView.FRAGMENT_SHADER
        assertTrue("Fragment shader must declare uDrapeAlpha", fs.contains("uniform float uDrapeAlpha;"))
        assertTrue("Fragment shader must blend drape alpha", fs.contains("gl_FragColor = vec4(drapeMapped, drapeAlpha);"))
    }

    @Test
    fun cameraYawSupportsUnrestricted360And720DegreeRotations() {
        for (allFours in listOf(false, true)) {
            val baseCam = VulvaCamera3D(yawDeg = 35f, pitchDeg = -18f, zoom = 0.45f, targetY = 1.2f, targetZ = 0.3f, allFours = allFours)
            val pBase = BlossomCameraProjector(baseCam, aspect = 0.75f).projectUnclamped(0.25f, 0.8f, 0.4f)!!
            for (extraTurns in listOf(360f, 720f, -360f, -720f)) {
                val spunCam = baseCam.copy(yawDeg = baseCam.yawDeg + extraTurns)
                val pSpun = BlossomCameraProjector(spunCam, aspect = 0.75f).projectUnclamped(0.25f, 0.8f, 0.4f)!!
                assertEquals("Screen X drifted after ${extraTurns}deg yaw (allFours=$allFours)", pBase.x, pSpun.x, 1e-3f)
                assertEquals("Screen Y drifted after ${extraTurns}deg yaw (allFours=$allFours)", pBase.y, pSpun.y, 1e-3f)
            }
        }
    }

    @Test
    fun allFoursPelvisThighsAndAnklesHaveCleanContoursAndTriangleValidity() {
        val state = VulvaDeformationState(
            allFoursMode = true,
            astra = AstraOptions.ALL,
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismProximalMedialThighVolume = true,
            betaRealismProximalMedialThighVolumeStrength = 0.75f,
            betaRealismProximalMedialSuperiorReach = 0.10f,
            betaRealismProximalMedialFemoralInfluence = 0.20f,
            betaRealismSdfThighOwnership = true,
            betaRealismCleanSdfThighRing = true,
            betaRealismGlutealFemoralContinuity = true,
            betaRealismInferomedialGlutealCoupling = true,
            betaRealismPelvicSeamContinuity = true,
            betaRealismInferiorGlutealReconcile = true,
            betaRealismCoreMaskSmoothAndGluteCurve = true,
            betaRealismPerinealProportion = true,
            betaRealismKneeDeformationCorrection = true,
            betaRealismJointVolumePreservation = true,
            betaRealismInferomedialGlutealVolume = true,
            betaRealismDistributedGlutealVolume = true
        )
        val scene = VulvaAnatomySceneMesh()
        scene.update(state, includeLithotomyBody = true)
        val supineScene = VulvaAnatomySceneMesh()
        supineScene.update(state.copy(allFoursMode = false), includeLithotomyBody = true)

        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        fun countTriWarnings(mesh: DynamicGlMesh): Pair<Int, Int> {
            val d = mesh.vertexData
            val idx = mesh.indexBuffer
            var red = 0
            var yellow = 0
            for (t in 0 until mesh.indexCount / 3) {
                val ao = (idx.get(t * 3).toInt() and 0xFFFF) * stride
                val bo = (idx.get(t * 3 + 1).toInt() and 0xFFFF) * stride
                val co = (idx.get(t * 3 + 2).toInt() and 0xFFFF) * stride
                val e1x = d[bo] - d[ao]; val e1y = d[bo + 1] - d[ao + 1]; val e1z = d[bo + 2] - d[ao + 2]
                val e2x = d[co] - d[ao]; val e2y = d[co + 1] - d[ao + 1]; val e2z = d[co + 2] - d[ao + 2]
                val e3x = d[co] - d[bo]; val e3y = d[co + 1] - d[bo + 1]; val e3z = d[co + 2] - d[bo + 2]
                val cx = e1y * e2z - e1z * e2y; val cy = e1z * e2x - e1x * e2z; val cz = e1x * e2y - e1y * e2x
                val area2 = sqrt(cx * cx + cy * cy + cz * cz)
                val align: Float
                val aspect: Float
                if (area2 < 1e-6f) {
                    align = -1f; aspect = 999f
                } else {
                    val anx = d[ao + 3] + d[bo + 3] + d[co + 3]
                    val any = d[ao + 4] + d[bo + 4] + d[co + 4]
                    val anz = d[ao + 5] + d[bo + 5] + d[co + 5]
                    val anLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-5f)
                    align = ((cx * anx + cy * any + cz * anz) / area2) / anLen
                    val l1 = sqrt(e1x * e1x + e1y * e1y + e1z * e1z)
                    val l2 = sqrt(e2x * e2x + e2y * e2y + e2z * e2z)
                    val l3 = sqrt(e3x * e3x + e3y * e3y + e3z * e3z)
                    aspect = maxOf(l1, l2, l3) * (l1 + l2 + l3) / (3.4641f * area2)
                }
                when {
                    align < -0.05f -> red++
                    align < 0.25f || aspect > 6.5f -> yellow++
                }
            }
            return red to yellow
        }

        val (bodyRed, _) = countTriWarnings(scene.blossomBodyMesh)
        val (patchRed, patchYellow) = countTriWarnings(scene.blossomVulvaPatchMesh)
        assertTrue("Body inverted triangles in All Fours should stay <= 24 (was $bodyRed)", bodyRed <= 24)
        assertTrue("Vulva patch inverted triangles should stay <= 10 (was $patchRed)", patchRed <= 10)
        assertTrue("Vulva patch stretched triangles should stay <= 550 (was $patchYellow)", patchYellow <= 550)

        // Vulva patch rim must not be torn away from its supine rest coordinates
        val pData = scene.blossomVulvaPatchMesh.vertexData
        val spData = supineScene.blossomVulvaPatchMesh.vertexData
        var maxPatchDisp = 0f
        for (v in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
            val k = v * stride
            val disp = dist(pData[k], pData[k + 1], pData[k + 2], spData[k], spData[k + 1], spData[k + 2])
            if (disp > maxPatchDisp) maxPatchDisp = disp
        }
        assertTrue("Worst vulva patch displacement in All Fours should stay < 0.20 (was $maxPatchDisp)", maxPatchDisp < 0.20f)

        // Check outer hip width, back-of-knee continuity, and absence of inner lower V-prongs
        val c = BlossomBodyBuilder.ALL_FOURS_FWD_Y
        val s = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
        val bBuf = scene.blossomBodyMesh.vertexBuffer
        var maxOuterHipX = 0f
        var backKneeD = -99f
        var innerVProngCount = 0
        for (v in 0 until scene.blossomBodyMesh.vertexCount) {
            val k = v * stride
            val x = bBuf[k]; val y = bBuf[k + 1]; val z = bBuf[k + 2]
            if (y > 1.8f) continue
            val p = AllFoursPelvis.surface(x, y, z)
            val ax = abs(p[0])
            val d = -c * p[1] + s * p[2]
            val h = -s * p[1] - c * p[2]
            if (h in -1.20f..-0.40f && ax > maxOuterHipX) maxOuterHipX = ax
            if (ax > 0.35f && abs(h - (-1.80f)) < 0.08f && d > backKneeD) backKneeD = d
            if (h in -0.60f..-0.30f && ax in 0.28f..0.45f && d > 1.40f) innerVProngCount++
        }
        assertTrue("Outer hip/thigh should stay streamlined without saddlebag bulge (maxX=$maxOuterHipX)", maxOuterHipX <= 2.04f)
        assertTrue("Posterior lower thigh should stay continuous above the knee without concave pinch (backKneeD=$backKneeD)", backKneeD >= 1.42f)
        assertEquals("Inner thighs below vulva must not pinch into sharp V-prongs", 0, innerVProngCount)

        // Verify GPU vertex shader alignPelvis stays 1:1 synced with AllFoursPelvis.kt
        val vs = com.example.ui.components.VulvaGlTextureView.VERTEX_SHADER
        assertTrue("Vertex shader must include frontThighAdv release", vs.contains("vec4 frontThighAdv = afProduct(afProduct(afWindow(X,0.24,0.68), afWindow(H,0.10,-0.38)), afWindow(D,0.55,-0.05));"))
        assertTrue("Vertex shader roll must match AllFoursPelvis", vs.contains("vec4 roll = afProduct(afValue(0.50)+0.15*afWindow(H,0.35,-0.80), afExcess(X,0.04,0.055),"))
        assertTrue("Vertex shader gluteal dome must match AllFoursPelvis", vs.contains("D += 0.30*afProduct(afWindow(U,0.22,1.08), afBell(H,0.56,0.94),"))
        assertTrue("Vertex shader subgluteal tuck must match AllFoursPelvis", vs.contains("D -= 0.18*afProduct(afWindow(U,0.28,1.02), afBell(H,-1.08,0.56),"))
    }

    private fun assertAllVerticesFinite(label: String, mesh: DynamicGlMesh) {
        val data = mesh.vertexData
        for (i in 0 until mesh.vertexCount * DynamicGlMesh.FLOATS_PER_VERTEX) {
            assertTrue("Non-finite vertex float at $i in $label: ${data[i]}", data[i].isFinite())
        }
    }
}
// AI Studio sync refresh 2026-12-22
