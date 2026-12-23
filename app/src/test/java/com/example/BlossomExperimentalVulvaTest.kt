package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import com.example.ui.components.vulvaReleaseFloor
import com.example.ui.components.vulvaTissueReleaseDampingRatio
import com.example.ui.components.vulvaElasticStep
import com.example.ui.components.vulvaPressMin
import com.example.ui.components.vulvaPullStep
import com.example.ui.components.vulvaPullAnchorY
import com.example.ui.components.vulvaPullReach
import com.example.ui.components.vulvaPullDragDelta
import com.example.ui.components.LEG_LABIA_CLOSE
import com.example.ui.components.VulvaGlTextureView
import com.example.ui.components.anusCenterYFor
import com.example.ui.components.hoodApexYFor
import com.example.ui.components.LABIA_REST_CLOSE
import com.example.ui.components.restClosedSpread
import com.example.ui.components.LEG_LABIA_OPEN
import com.example.ui.components.legCoupledLabia
import com.example.ui.components.legCoupledSpread
import com.example.ui.components.legLabiaBias
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Beta Lab "Vulva realism" switches. Every switch is off by default and, while off, every vulva mesh must be
 * bit-identical to the default state's. Each test turns on only the switch it is about.
 */
class BlossomExperimentalVulvaTest {

    @Test
    fun theAppStartsWithEverySwitchOnButSmootherInnerLabiaAndAllOffClearsThem() {
        // The renderer's own default stays the shipped vulva; the app session turns the realism on.
        assertEquals(VulvaRealism(), VulvaDeformationState().vulvaRealism)
        assertEquals(0, VulvaRealism().enabledCount)
        assertEquals(29, VulvaRealism.ALL.enabledCount)
        assertEquals(
            VulvaRealism.ALL.copy(
                smoothInnerLabia = false, organicVestibule = false, onBackExamAngle = false,
                onBackAllFoursPlacement = false, pelvisJoint = false
            ),
            VulvaRealism.DEFAULT
        )
        val session = BlossomViewportSessionState()
        assertEquals(VulvaRealism.DEFAULT, session.vulvaRealism)
        session.vulvaRealism = VulvaRealism.ALL
        session.disableAllBetaToggles()
        assertEquals("All off must clear every realism switch", VulvaRealism(), session.vulvaRealism)
    }

    @Test
    fun closerRestClosesTheRestingLabiaButNotAFullSpread() {
        val pressMin = vulvaPressMin(1f, pressTogether = true)
        assertEquals(-LABIA_REST_CLOSE, restClosedSpread(0f, pressMin), 1e-6f)
        assertEquals("a full spread opens as wide as before", 1f, restClosedSpread(1f, pressMin), 1e-6f)
        assertEquals("pressing ends at the same limit", pressMin, restClosedSpread(pressMin, pressMin), 1e-6f)
        // Smooth and monotone from the press limit to a full spread: no jump at rest.
        var prev = restClosedSpread(pressMin, pressMin)
        var v = pressMin + 0.01f
        while (v <= 1f) {
            val now = restClosedSpread(v, pressMin)
            assertTrue("monotone at $v", now > prev)
            assertTrue("smooth at $v", now - prev < 0.02f)
            prev = now; v += 0.01f
        }
        // Without "Press together" the hand can't press, and rest still closes a little.
        assertEquals(-LABIA_REST_CLOSE, restClosedSpread(0f, 0f), 1e-6f)
        val shown = legCoupledLabia(0f, 0f, 0f, 0f, 0f, 0f, on = true, pressTogether = true, maxSpread = 1f, restClose = true)
        shown.forEach { assertEquals(-LABIA_REST_CLOSE, it, 1e-6f) }
        val off = legCoupledLabia(0.3f, 0.3f, 0.2f, 0.2f, 0f, 0f, on = false, pressTogether = true, maxSpread = 1f, restClose = false)
        assertArrayEquals(floatArrayOf(0.3f, 0.3f, 0.2f, 0.2f), off, 0f)
    }

    @Test
    fun legsSpreadWidePartTheLabiaAndClosedLegsPressThem() {
        // Her resting stance and small leg movements leave the labia alone.
        assertEquals(0f, legLabiaBias(0f), 0f)
        assertEquals(0f, legLabiaBias(0.12f), 0f)
        assertEquals(0f, legLabiaBias(-0.12f), 0f)
        // Fully open or closed legs pull lightly: at most a quarter of the way to a full hand spread.
        assertEquals(LEG_LABIA_OPEN, legLabiaBias(1f), 1e-6f)
        assertEquals(-LEG_LABIA_CLOSE, legLabiaBias(-1f), 1e-6f)
        assertTrue(LEG_LABIA_OPEN in 0.1f..0.25f && LEG_LABIA_CLOSE in 0.05f..LEG_LABIA_OPEN)
        // Smooth and steady: never reverses, never jumps.
        var prev = legLabiaBias(-1f)
        for (k in -39..40) {
            val b = legLabiaBias(k / 40f)
            assertTrue(b >= prev - 1e-7f)
            assertTrue(abs(b - prev) < 0.02f)
            prev = b
        }
        val maxSpread = 0.6f
        val shown = legCoupledLabia(0f, 0f, 0f, 0f, 1f, -1f, on = true, pressTogether = true, maxSpread = maxSpread)
        assertTrue("left leg wide parts the left labia", shown[0] > 0.15f)
        assertTrue("right leg closed presses the right labia", shown[1] < -0.05f)
        assertTrue("inner labia follow, less", shown[2] > 0.02f && shown[2] < shown[0])
        // Off: the hand-held values, untouched.
        assertArrayEquals(floatArrayOf(0.3f, 0.2f, 0.1f, 0f),
            legCoupledLabia(0.3f, 0.2f, 0.1f, 0f, 1f, -1f, on = false, pressTogether = true, maxSpread = maxSpread), 0f)
        // Elastic: a fully stretched labium takes no more pull, and closed legs never press past closed without
        // "Press together".
        assertEquals(maxSpread, legCoupledSpread(maxSpread, 1f, maxSpread, 0f), 1e-6f)
        assertTrue(legCoupledSpread(0.5f * maxSpread, 1f, maxSpread, 0f) < 0.5f * maxSpread + LEG_LABIA_OPEN * 0.6f)
        assertEquals(0f, legCoupledSpread(0f, -1f, maxSpread, vulvaPressMin(maxSpread, false)), 0f)
        assertEquals(0f, legCoupledLabia(0f, 0f, 0f, 0f, -1f, -1f, on = true, pressTogether = false, maxSpread = maxSpread)[0], 0f)
    }

    @Test
    fun flagOffMeshesMatchDefaultAndToggleBackRestoresThem() {
        val scene = VulvaAnatomySceneMesh()
        val base = VulvaDeformationState()
        scene.update(base, includeLithotomyBody = true)
        val patch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        val arch = scene.labiaHoodArchMesh.vertexData.copyOf()
        val glans = scene.glansMesh.vertexData.copyOf()

        scene.update(base.copy(vulvaRealism = VulvaRealism.ALL), includeLithotomyBody = true)
        scene.update(base.copy(vulvaRealism = VulvaRealism()), includeLithotomyBody = true)
        assertTrue("patch must return to baseline", patch.contentEquals(scene.blossomVulvaPatchMesh.vertexData))
        assertTrue("arch must return to baseline", arch.contentEquals(scene.labiaHoodArchMesh.vertexData))
        assertTrue("glans must return to baseline", glans.contentEquals(scene.glansMesh.vertexData))
    }

    /** Highest arch (hood/labia sheet) z within [radius] of (x, y) in plan view, or -inf if none. */
    private fun archTopZ(scene: VulvaAnatomySceneMesh, x: Float, y: Float, radius: Float): Float {
        val d = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        var best = Float.NEGATIVE_INFINITY
        var i = 0
        while (i + 2 < d.size) {
            val dx = d[i] - x; val dy = d[i + 1] - y
            if (dx * dx + dy * dy < radius * radius && d[i + 2] > best) best = d[i + 2]
            i += n
        }
        return best
    }

    /** Glans apex (front-most vertex): x, y, z. */
    private fun glansApex(scene: VulvaAnatomySceneMesh): FloatArray {
        val d = scene.glansMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        var bi = 0
        var i = 0
        while (i + 2 < d.size) { if (d[i + 2] > d[bi + 2]) bi = i; i += n }
        return floatArrayOf(d[bi], d[bi + 1], d[bi + 2])
    }

    private val hoodBase = VulvaDeformationState(
        betaV2NonInvertingLabiaFold = true,
        betaV2BalancedUpperVulvaDepthWithCrest = true
    )

    private fun hoodWith(r: VulvaRealism) = hoodBase.copy(vulvaRealism = r)

    /** Weighted sum of every float in the vulva meshes: a fingerprint of the whole shape and material. */
    private fun meshFingerprint(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): Double {
        scene.update(st, includeLithotomyBody = true)
        var sum = 0.0
        for (m in listOf(scene.blossomVulvaPatchMesh, scene.labiaHoodArchMesh, scene.glansMesh, scene.pelvisMesh)) {
            val d = m.vertexData
            for (i in d.indices) sum += d[i].toDouble() * ((i % 7) + 1)
        }
        return sum
    }

    /** States that exercise every experimental branch: rest, spread, pressed, pulled, aroused, retracted. */
    private fun characterisationStates(on: VulvaDeformationState): List<VulvaDeformationState> = listOf(
        on,
        on.copy(leftOuter = 0.35f, rightOuter = 0.35f, leftInner = 0.35f, rightInner = 0.35f),
        on.copy(leftOuter = -0.08f, rightOuter = -0.08f, leftInner = -0.08f, rightInner = -0.08f),
        on.copy(leftPullX = -0.04f, leftPullY = 0f, leftPullAnchorY = 0.05f),
        on.copy(clitoralEngorgement = 0.5f),
        on.copy(hoodRetract = 1f)
    )

    @Test
    fun everySwitchOnKeepsItsRecordedLook() {
        val scene = VulvaAnatomySceneMesh()
        // A pin on the whole look with every switch on, so no change to it goes unnoticed. Recorded when the natural
        // hood, tissue texture and anus detail went in, re-recorded for the deeper anus and the canal's softer opening shadow,
        // and again for the shut slit opening, the shallower vestibule and the stronger rub, and for the seamless inner-labia
        // roots and the larger opening, for the longer outer fade of the finger pull, and for the six-switch anatomical
        // refinement pass, and for the puffier outer labia on her back, and for the cleft's shadow ending where the cheeks meet;
        // re-record only for an intended change.
        val recorded = doubleArrayOf(268499.292428716, 280795.00275609305, 271208.54477100394, 268473.79839147185, 272592.4365915572, 270925.8964652498)
        characterisationStates(hoodWith(VulvaRealism.ALL)).forEachIndexed { k, st ->
            val got = meshFingerprint(scene, st)
            assertEquals(
                "state $k: every switch on must keep its recorded look",
                recorded[k],
                got,
                abs(recorded[k]) * 1e-7
            )
        }
    }

    @Test
    fun eachRealismSwitchAloneChangesTheVulva() {
        val scene = VulvaAnatomySceneMesh()
        val spread = hoodBase.copy(leftOuter = 0.35f, rightOuter = 0.35f, leftInner = 0.35f, rightInner = 0.35f)
        val cases = listOf(
            Triple("hooded clitoris", VulvaRealism(hoodedClitoris = true), hoodBase),
            Triple("lifelike tissue", VulvaRealism(lifelikeTissue = true), hoodBase),
            Triple("spread keeps anatomy", VulvaRealism(spreadKeepsAnatomy = true), spread),
            Triple("follow-through and swelling", VulvaRealism(followThrough = true), hoodBase.copy(clitoralEngorgement = 0.5f)),
            Triple("press together", VulvaRealism(pressTogether = true),
                hoodBase.copy(leftOuter = -0.08f, rightOuter = -0.08f, leftInner = -0.08f, rightInner = -0.08f)),
            Triple("pull under the finger", VulvaRealism(pullUnderFinger = true), hoodBase.copy(leftPullX = -0.04f, leftPullAnchorY = 0.05f)),
            Triple("smoother inner labia", VulvaRealism(smoothInnerLabia = true), hoodBase),
            Triple("ruffled edges", VulvaRealism(ruffledEdges = true), hoodBase),
            Triple("opening detail", VulvaRealism(openingDetail = true), hoodBase),
            Triple("closed opening", VulvaRealism(closedOpening = true), spread),
            Triple("fuller outer labia", VulvaRealism(fullerOuterLabia = true), hoodBase),
            Triple("natural clitoral hood", VulvaRealism(naturalHood = true), hoodBase),
            Triple("tissue texture", VulvaRealism(tissueTexture = true), hoodBase),
            Triple("anus detail", VulvaRealism(analDetail = true), hoodBase),
            Triple("shallower vestibule", VulvaRealism(shallowVestibule = true), hoodBase),
            Triple("seamless inner labia", VulvaRealism(seamlessInnerLabia = true), hoodBase),
            Triple("smooth clitoral hood", VulvaRealism(smoothClitoralHood = true), hoodBase),
            Triple("fleshy labial contours", VulvaRealism(fleshyLabialContours = true), hoodBase),
            Triple("organic vestibule", VulvaRealism(organicVestibule = true), hoodBase),
            Triple("seamless transitions", VulvaRealism(seamlessTransitions = true), hoodBase)
        )
        for ((name, r, st) in cases) {
            val off = meshFingerprint(scene, st)
            val on = meshFingerprint(scene, st.copy(vulvaRealism = r))
            assertTrue("$name alone must change the vulva", abs(on - off) > 1e-3)
            assertEquals("$name off again must restore it", off, meshFingerprint(scene, st), 0.0)
        }
    }

    @Test
    fun spreadAnatomyAloneLeavesTheHoodAlone() {
        val scene = VulvaAnatomySceneMesh()
        for (retract in floatArrayOf(0f, 1f)) {
            val off = hoodBase.copy(hoodRetract = retract)
            scene.update(off, includeLithotomyBody = true)
            val arch = scene.labiaHoodArchMesh.vertexData.copyOf()
            val glans = scene.glansMesh.vertexData.copyOf()
            scene.update(off.copy(vulvaRealism = VulvaRealism(spreadKeepsAnatomy = true)), includeLithotomyBody = true)
            assertTrue("retract $retract: the hood must stay the shipped hood", arch.contentEquals(scene.labiaHoodArchMesh.vertexData))
            assertTrue("retract $retract: the glans must stay the shipped glans", glans.contentEquals(scene.glansMesh.vertexData))
        }
    }

    @Test
    fun releaseNeverDipsBelowClosedWithoutPress() {
        assertEquals(0f, vulvaReleaseFloor(pressTogether = false))
        assertEquals(null, vulvaReleaseFloor(pressTogether = true))
    }

    @Test
    fun hoodCoversUpperGlansAtRestAndUncoversItWhenRetracted() {
        val hoodState = hoodWith(VulvaRealism(hoodedClitoris = true))
        val scene = VulvaAnatomySceneMesh()
        scene.update(hoodState.copy(hoodRetract = 0f), includeLithotomyBody = true)
        val d = scene.glansMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val apex = glansApex(scene)
        val topY = (0 until d.size / n).maxOf { d[it * n + 1] }
        var checked = 0
        var covered = 0
        for (k in 0 until d.size / n) {
            val x = d[k * n]; val y = d[k * n + 1]; val z = d[k * n + 2]
            if (kotlin.math.abs(x) < 0.006f && y > apex[1] && y < apex[1] + 0.8f * (topY - apex[1])) {
                checked++
                if (archTopZ(scene, x, y, 0.008f) > z) covered++
            }
        }
        assertTrue("need glans samples in the upper half", checked > 0)
        assertEquals("hood must cover the upper half of the glans at rest", checked, covered)

        scene.update(hoodState.copy(hoodRetract = 1f), includeLithotomyBody = true)
        val apexR = glansApex(scene)
        assertTrue("retracted hood must leave the glans apex exposed",
            archTopZ(scene, apexR[0], apexR[1], 0.008f) < apexR[2])
    }

    @Test
    fun theHoodedGlansIsAFifthLarger() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(hoodWith(VulvaRealism(hoodedClitoris = true)), includeLithotomyBody = true)
        val g = scene.glansMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val xs = (0 until g.size / n).map { g[it * n] }
        val ys = (0 until g.size / n).map { g[it * n + 1] }
        // Before this change the hooded glans was 0.05346 wide and 0.05968 tall.
        val width = xs.max() - xs.min()
        val height = ys.max() - ys.min()
        assertEquals("width $width", 1.2f * 0.05346f, width, 0.03f * 1.2f * 0.05346f)
        assertEquals("height $height", 1.2f * 0.05968f, height, 0.03f * 1.2f * 0.05968f)
    }

    @Test
    fun labiaFreeEdgeIsDarkerAndOuterFaceDrierWithFlagOn() {
        val hoodState = hoodWith(VulvaRealism(lifelikeTissue = true))
        val scene = VulvaAnatomySceneMesh()
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((scene.archRows - 1) * 0.75f).toInt() // a mid-labia row on the right side
        fun rowStats(st: VulvaDeformationState): FloatArray {
            scene.update(st, includeLithotomyBody = true)
            val d = scene.labiaHoodArchMesh.vertexData
            var maxPig = 0f
            for (c in 0 until scene.archCols) maxPig = maxOf(maxPig, d[(r * scene.archCols + c) * n + 9])
            // outer face, short of the outer seam where the sheet takes the body's own wetness
            val cs = (scene.archCols / 2) until (scene.archCols * 4 / 5)
            val outerWet = cs.map { d[(r * scene.archCols + it) * n + 7] }.average().toFloat()
            return floatArrayOf(maxPig, outerWet)
        }
        val off = rowStats(hoodState.copy(vulvaRealism = VulvaRealism()))
        val on = rowStats(hoodState)
        assertTrue("free edge must be more pigmented: off=${off[0]} on=${on[0]}", on[0] > off[0] + 0.05f)
        assertTrue("outer face must be drier: off=${off[1]} on=${on[1]}", on[1] < off[1])
    }

    /** Outer labia (left) along y = 0: peak heightfield lift, and how far the crest stands above its medial side. */
    private fun majora(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): FloatArray {
        var peak = -9f
        var peakX = 0f
        var x = -0.6f
        while (x < -0.02f) {
            val d = scene.evaluateVulvaDetailForTest(x, 0f, st)[0]
            if (d > peak) { peak = d; peakX = x }
            x += 0.005f
        }
        return floatArrayOf(peak, peak - scene.evaluateVulvaDetailForTest(peakX + 0.10f, 0f, st)[0])
    }

    /** Mid-labia arch row (right side): how far the inner labia's crest stands above the sheet's outer seam. */
    private fun minoraRimOverOuter(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): Float {
        scene.update(st, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((scene.archRows - 1) * 0.75f).toInt()
        var top = -9f
        for (c in 0 until scene.archCols) top = maxOf(top, a[(r * scene.archCols + c) * n + 2])
        return top - a[(r * scene.archCols + scene.archCols - 1) * n + 2]
    }

    @Test
    fun spreadKeepsOuterLabiaVolumeAndInnerLabiaDistinct() {
        val hoodState = hoodWith(VulvaRealism(spreadKeepsAnatomy = true))
        val scene = VulvaAnatomySceneMesh()
        val sp = 0.8f
        val spread = hoodState.copy(leftOuter = sp, rightOuter = sp, leftInner = sp, rightInner = sp)
        val rest = majora(scene, hoodState)
        val open = majora(scene, spread)
        assertTrue("outer labia keep their height: rest=${rest[0]} open=${open[0]}", open[0] >= 0.85f * rest[0])
        assertTrue("outer labia keep a medial roll: rest=${rest[1]} open=${open[1]}", open[1] >= 0.5f * rest[1])
        val rimOff = minoraRimOverOuter(scene, spread.copy(vulvaRealism = VulvaRealism()))
        val rimOn = minoraRimOverOuter(scene, spread)
        assertTrue("inner labia stand clear of the outer labia: off=$rimOff on=$rimOn", rimOn >= rimOff + 0.010f)
    }

    /** Highest inner-labia crest over the mid-labia arch row (right side). */
    private fun minoraCrestZ(scene: VulvaAnatomySceneMesh): Float {
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((scene.archRows - 1) * 0.75f).toInt()
        var top = -9f
        for (c in 0 until scene.archCols) top = maxOf(top, a[(r * scene.archCols + c) * n + 2])
        return top
    }

    @Test
    fun arousalSwellsTheLabiaAndTracksLiveEngorgement() {
        val hoodState = hoodWith(VulvaRealism(followThrough = true))
        val scene = VulvaAnatomySceneMesh()
        scene.update(hoodState.copy(clitoralEngorgement = 0f), includeLithotomyBody = true)
        val calm = minoraCrestZ(scene)
        // engorgement alone changing must still reshape the labia (not just the glans)
        scene.update(hoodState.copy(clitoralEngorgement = 0.5f), includeLithotomyBody = true)
        val aroused = minoraCrestZ(scene)
        assertTrue("labia must swell with arousal: calm=$calm aroused=$aroused", aroused > calm + 0.004f)

        scene.update(hoodState.copy(vulvaRealism = VulvaRealism(), clitoralEngorgement = 0f), includeLithotomyBody = true)
        val offCalm = minoraCrestZ(scene)
        scene.update(hoodState.copy(vulvaRealism = VulvaRealism(), clitoralEngorgement = 0.5f), includeLithotomyBody = true)
        assertEquals("flag off: labia unchanged by engorgement", offCalm, minoraCrestZ(scene), 0f)
    }

    /** Peak overshoot of a unit release simulated with the given damping ratio (unit stiffness). */
    private fun simulatedOvershoot(zeta: Float): Float {
        var x = 1.0; var v = 0.0; var minX = 1.0
        val k = 1.0; val c = 2.0 * zeta; val dt = 0.001
        repeat(20000) { v += (-k * x - c * v) * dt; x += v * dt; if (x < minX) minX = x }
        return (-minX).toFloat().coerceAtLeast(0f)
    }

    @Test
    fun releaseSpringFollowsThroughWithFlagOn() {
        val norm = 0.57f / 0.40f // default resistance over the curve reference
        val off = simulatedOvershoot(vulvaTissueReleaseDampingRatio(norm, followThrough = false))
        val on = simulatedOvershoot(vulvaTissueReleaseDampingRatio(norm, followThrough = true))
        assertEquals("flag off keeps the shipped damping", 0.76f + 0.06f * 1.425f, vulvaTissueReleaseDampingRatio(norm, false), 1e-6f)
        assertTrue("flag on must visibly follow through: off=$off on=$on", on >= 0.08f && on > 2f * off)
    }

    @Test
    fun pressFloorIsExperimentalOnlyAndClamps() {
        assertEquals(0f, vulvaPressMin(0.43f, pressTogether = false), 0f)
        val floor = vulvaPressMin(0.43f, pressTogether = true)
        assertEquals(-0.1075f, floor, 1e-6f)
        assertEquals("shipped drag stops at closed", 0f, vulvaElasticStep(0.02f, -1f, 0.43f, 0.57f), 0f)
        assertEquals("experimental drag stops at the press floor", floor, vulvaElasticStep(0.02f, -1f, 0.43f, 0.57f, floor), 1e-6f)
    }

    @Test
    fun pressedLabiaBulgeWithoutCrossing() {
        val hoodState = hoodWith(VulvaRealism(pressTogether = true))
        val scene = VulvaAnatomySceneMesh()
        val p = vulvaPressMin(0.43f, pressTogether = true)
        val pressed = hoodState.copy(leftOuter = p, rightOuter = p, leftInner = p, rightInner = p)
        val rest = majora(scene, hoodState)
        val squeezed = majora(scene, pressed)
        assertTrue("pressed outer labia bulge: rest=${rest[0]} pressed=${squeezed[0]}", squeezed[0] > rest[0] + 0.006f)
        scene.update(pressed, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        for (r in 0 until scene.archRows) {
            val arcS = r.toFloat() / (scene.archRows - 1) * 2f - 1f
            if (kotlin.math.abs(arcS) !in 0.30f..0.85f) continue
            for (c in 0 until scene.archCols) {
                val x = a[(r * scene.archCols + c) * n]
                assertTrue("row $r col $c crossed the midline: x=$x", if (arcS < 0f) x <= 0.001f else x >= -0.001f)
                assertFalse("NaN at row $r col $c", x.isNaN() || a[(r * scene.archCols + c) * n + 2].isNaN())
            }
        }
    }

    @Test
    fun twoFingersOnOneSideStretchItInBothPlacesWithoutFolding() {
        val scene = VulvaAnatomySceneMesh()
        val base = hoodWith(VulvaRealism(pullUnderFinger = true))
        val top = base.copy(leftPullX = -0.06f, leftPullAnchorY = 0.15f)
        val both = top.copy(leftPull2X = -0.06f, leftPull2AnchorY = -0.32f)
        val atTop = scene.labiaPullForwardForTest(-0.15f, 0.15f, both)[0] + 0.15f
        val atBottom = scene.labiaPullForwardForTest(-0.15f, -0.32f, both)[0] + 0.15f
        val bottomTopOnly = scene.labiaPullForwardForTest(-0.15f, -0.32f, top)[0] + 0.15f
        assertTrue("stretched at the top: $atTop", atTop < -0.04f)
        assertTrue("and at the bottom at the same time: $atBottom vs one finger $bottomTopOnly", atBottom < -0.04f && atBottom < bottomTopOnly - 0.025f)
        // The other side is untouched.
        assertEquals(0.15f, scene.labiaPullForwardForTest(0.15f, -0.32f, both)[0], 0f)
        // Two fingers each at the limit, anywhere along the side, never fold the skin over itself.
        var worst = Float.POSITIVE_INFINITY
        val reach = vulvaPullReach(0f)
        for (a1 in floatArrayOf(-0.40f, -0.15f, 0.10f)) for (a2 in floatArrayOf(-0.40f, -0.15f, 0.20f)) {
            val st = base.copy(leftPullX = -reach[0], leftPullAnchorY = a1, leftPull2X = -reach[0] * 0.7f, leftPull2Y = reach[2] * 0.7f, leftPull2AnchorY = a2)
            worst = minOf(worst, minPullJacobian(scene, st, true))
        }
        assertTrue("two pulls fold the skin: min Jacobian $worst", worst > 0.08f)
    }

    @Test
    fun withADildoInAFingerHighUpLeavesItsPartingAtTheOpening() {
        val scene = VulvaAnatomySceneMesh()
        val base = hoodWith(VulvaRealism(pullUnderFinger = true)).copy(canalToy = 3, canalToyInsert = 0.5f)
        val parted = scene.labiaPullForwardForTest(-0.08f, -0.17f, base)[0]
        assertTrue("the dildo parts the labia at the opening: $parted", parted < -0.11f)
        // Stretching the top (as for rubbing the clitoris) keeps the opening parted and stretches the top too.
        val pulled = base.copy(leftPullX = -0.06f, leftPullAnchorY = 0.18f)
        assertTrue("still parted at the opening", scene.labiaPullForwardForTest(-0.08f, -0.17f, pulled)[0] < parted + 0.003f)
        assertTrue("and stretched at the top", scene.labiaPullForwardForTest(-0.12f, 0.18f, pulled)[0] < -0.16f)
    }

    @Test
    fun localPullMovesTheTissueUnderTheFingerMost() {
        val hoodState = hoodWith(VulvaRealism(pullUnderFinger = true))
        val scene = VulvaAnatomySceneMesh()
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val anchor = -0.10f
        scene.update(hoodState, includeLithotomyBody = true)
        val rest = scene.labiaHoodArchMesh.vertexData.copyOf()
        val pulled = hoodState.copy(leftPullX = -0.03f, leftPullY = -0.06f, leftPullAnchorY = anchor)
        scene.update(pulled, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData
        val crestCol = (scene.archCols * 0.30f).toInt()
        var nearSum = 0f; var nearN = 0; var endMax = 0f; var rightMax = 0f
        for (r in 0 until scene.archRows) {
            val arcS = r.toFloat() / (scene.archRows - 1) * 2f - 1f
            val i = (r * scene.archCols + crestCol) * n
            val y0 = rest[i + 1]
            val dy = a[i + 1] - y0
            if (arcS < 0f) {
                if (kotlin.math.abs(y0 - anchor) < 0.04f) { nearSum += dy; nearN++ }
                if (y0 > 0.24f || y0 < -0.42f) endMax = maxOf(endMax, kotlin.math.abs(dy))
            } else {
                for (c in 0 until scene.archCols) {
                    val j = (r * scene.archCols + c) * n
                    rightMax = maxOf(rightMax, kotlin.math.abs(a[j] - rest[j]), kotlin.math.abs(a[j + 1] - rest[j + 1]))
                }
            }
        }
        val near = nearSum / nearN.coerceAtLeast(1)
        assertTrue("tissue at the finger moves down: mean dy=$near over $nearN rows", nearN > 0 && near < -0.03f)
        assertTrue("attached ends stay put: max |dy|=$endMax", endMax < 0.010f)
        assertEquals("other side untouched", 0f, rightMax, 1e-6f)
        val restL = scene.evaluateVulvaDetailForTest(-0.18f, anchor, hoodState)[0]
        val pullL = scene.evaluateVulvaDetailForTest(-0.18f, anchor, pulled)[0]
        assertTrue("outer skin under the finger moves too: rest=$restL pulled=$pullL", kotlin.math.abs(pullL - restL) > 1e-3f)
        assertEquals("outer skin far from the finger stays",
            scene.evaluateVulvaDetailForTest(0.18f, anchor, hoodState)[0], scene.evaluateVulvaDetailForTest(0.18f, anchor, pulled)[0], 0f)
        val off = pulled.copy(vulvaRealism = VulvaRealism())
        scene.update(off, includeLithotomyBody = true)
        val offArch = scene.labiaHoodArchMesh.vertexData.copyOf()
        scene.update(hoodState.copy(vulvaRealism = VulvaRealism()), includeLithotomyBody = true)
        assertTrue("switch off ignores the pull", offArch.contentEquals(scene.labiaHoodArchMesh.vertexData))
    }

    @Test
    fun pullFollowsTheFingerUpToItsLimitAndAnchorsAtTheTouch() {
        val small = vulvaPullStep(0f, 0f, -0.01f, -0.005f, 0f, -1f)
        assertEquals(-0.01f, small[0], 1e-6f)
        assertEquals(-0.005f, small[1], 1e-6f)
        var p = floatArrayOf(0f, 0f)
        repeat(400) { p = vulvaPullStep(p[0], p[1], 0f, -0.01f, 0f, -1f) }
        assertEquals("pull stops at its limit", vulvaPullReach(0f)[2], -p[1], 1e-5f)
        val back = vulvaPullStep(p[0], p[1], 0f, 0.01f, 0f, -1f)
        assertEquals("pushing back is not resisted", p[1] + 0.01f, back[1], 1e-6f)
        assertTrue("touch near the top anchors high", vulvaPullAnchorY(0.25f) > vulvaPullAnchorY(0.70f))
        assertEquals(0.22f, vulvaPullAnchorY(0.08f), 0f)
    }

    /** Highest arch z per row (the inner labia's free edge) for rows of one side within |arcS| in [0.30, 0.80]. */
    private fun crestProfile(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState, left: Boolean): FloatArray {
        scene.update(st, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val out = ArrayList<Float>()
        for (r in 0 until scene.archRows) {
            val arcS = r.toFloat() / (scene.archRows - 1) * 2f - 1f
            if ((arcS < 0f) != left || kotlin.math.abs(arcS) !in 0.30f..0.80f) continue
            // The free edge lies in the inner half of the row; further out the row climbs onto the outer labia.
            var top = -9f
            for (c in 0 until scene.archCols / 2) top = maxOf(top, a[(r * scene.archCols + c) * n + 2])
            out.add(top)
        }
        if (left) out.reverse() // both sides ordered from the top of the labium downward
        return out.toFloatArray()
    }

    private fun roughness(z: FloatArray): Float {
        var sum = 0f
        for (i in 1 until z.size - 1) sum += kotlin.math.abs(z[i + 1] - 2f * z[i] + z[i - 1])
        return sum / (z.size - 2)
    }

    @Test
    fun innerLabiaFreeEdgesAreRuffledAndUneven() {
        val hoodState = hoodWith(VulvaRealism(ruffledEdges = true))
        val scene = VulvaAnatomySceneMesh()
        val off = hoodState.copy(vulvaRealism = VulvaRealism())
        val roughOff = roughness(crestProfile(scene, off, left = true))
        val lOn = crestProfile(scene, hoodState, left = true)
        val rOn = crestProfile(scene, hoodState, left = false)
        assertTrue("ruffled free edge: off=$roughOff on=${roughness(lOn)}", roughness(lOn) > 1.6f * roughOff)
        val lOff = crestProfile(scene, off, left = true)
        val rOff = crestProfile(scene, off, left = false)
        fun meanDiff(a: FloatArray, b: FloatArray): Float {
            val m = minOf(a.size, b.size); var d = 0f
            for (i in 0 until m) d += kotlin.math.abs(a[i] - b[i]); return d / m
        }
        // Each side gets its own ruffle, not a mirror copy of the other's.
        val m = minOf(lOn.size, rOn.size, lOff.size, rOff.size)
        val addedL = FloatArray(m) { lOn[it] - lOff[it] }
        val addedR = FloatArray(m) { rOn[it] - rOff[it] }
        assertTrue("each side's edge detail is its own: ${meanDiff(addedL, addedR)}", meanDiff(addedL, addedR) > 0.002f)
    }

    @Test
    fun smallFoldsRunFromUnderTheClitorisIntoTheInnerLabia() {
        val hoodState = hoodWith(VulvaRealism(ruffledEdges = true))
        val scene = VulvaAnatomySceneMesh()
        fun prominence(st: VulvaDeformationState, x: Float): Float {
            val y = 0.18f
            val c = scene.evaluateVulvaDetailForTest(x, y, st)[0]
            return c - 0.5f * (scene.evaluateVulvaDetailForTest(x - 0.014f, y, st)[0] + scene.evaluateVulvaDetailForTest(x + 0.014f, y, st)[0])
        }
        val off = hoodState.copy(vulvaRealism = VulvaRealism())
        for (x in floatArrayOf(-0.0315f, 0.0315f)) {
            val pOn = prominence(hoodState, x)
            val pOff = prominence(off, x)
            assertTrue("fold ridge at x=$x: off=$pOff on=$pOn", pOn > 0.0015f && pOn > pOff + 0.0015f)
        }
    }

    @Test
    fun ruffledEdgesAndFrenulumFoldsAreAThirdStronger() {
        val scene = VulvaAnatomySceneMesh()
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val on = hoodWith(VulvaRealism(ruffledEdges = true))
        scene.update(hoodBase, includeLithotomyBody = true)
        val off = scene.labiaHoodArchMesh.vertexData.copyOf()
        scene.update(on, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData
        var most = 0f
        var i = 2
        while (i < a.size) { most = maxOf(most, abs(a[i] - off[i])); i += n }
        val fold = scene.evaluateVulvaDetailForTest(-0.0292f, 0.1855f, on)[0] -
            scene.evaluateVulvaDetailForTest(-0.0292f, 0.1855f, hoodBase)[0]
        // Before this change: 0.011688 most edge lift, 0.010081 frenulum fold height.
        assertEquals("edge detail $most", 1.3f * 0.011688f, most, 0.02f * 1.3f * 0.011688f)
        assertEquals("frenulum fold $fold", 1.3f * 0.010081f, fold, 0.02f * 1.3f * 0.010081f)
    }

    /** Outer labia (left) across y: heightfield lift and pigment from x = -0.40 to -0.06, every 0.005. */
    private fun outerLabiaProfile(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState, y: Float): Array<FloatArray> {
        val k = 69
        val dz = FloatArray(k)
        val pig = FloatArray(k)
        for (i in 0 until k) {
            val e = scene.evaluateVulvaDetailForTest(-0.40f + 0.005f * i, y, st)
            dz[i] = e[0]; pig[i] = e[4]
        }
        return arrayOf(dz, pig)
    }

    private fun localMaxima(z: FloatArray): Int = (1 until z.size - 1).count { z[it] > z[it - 1] && z[it] >= z[it + 1] }

    @Test
    fun fullerOuterLabiaArePlumperDarkerAndSmooth() {
        val scene = VulvaAnatomySceneMesh()
        val on = hoodWith(VulvaRealism(fullerOuterLabia = true))
        for (y in floatArrayOf(-0.20f, -0.10f, 0.0f, 0.10f)) {
            val (dzOff, pigOff) = outerLabiaProfile(scene, hoodBase, y)
            val (dzOn, pigOn) = outerLabiaProfile(scene, on, y)
            val peakOff = dzOff.max()
            val peakOn = dzOn.max()
            assertTrue("y=$y plumper: off=$peakOff on=$peakOn", peakOn >= 1.15f * peakOff)
            // Rounder: across the 0.12 between the crest and the cleft, the labium stays fuller before rolling down.
            val crest = dzOn.indices.maxBy { dzOn[it] }
            val span = crest..minOf(crest + 24, dzOn.size - 1)
            val medialOn = span.map { dzOn[it] }.average().toFloat() / dzOn[crest]
            val medialOff = span.map { dzOff[it] }.average().toFloat() / dzOff[crest]
            assertTrue("y=$y fuller top: off=$medialOff on=$medialOn", medialOn > medialOff + 0.03f)
            assertTrue("y=$y darker skin: off=${pigOff[crest]} on=${pigOn[crest]}", pigOn[crest] > pigOff[crest] + 0.03f)
            // One smooth crest across the labium: no ripple bands running alongside the cleft.
            assertEquals("y=$y one crest, got ${dzOn.joinToString()}", 1, localMaxima(dzOn))
        }
    }

    /** Inner face of an arch row: (rise from the root to the free edge, steepest rise per unit run). */
    private fun innerFace(scene: VulvaAnatomySceneMesh, arcS: Float): FloatArray {
        val a = scene.labiaHoodArchMesh.vertexData
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val r = ((arcS + 1f) * 0.5f * (scene.archRows - 1)).toInt()
        var crest = 0
        for (c in 0 until scene.archCols) if (a[(r * scene.archCols + c) * n + 2] > a[(r * scene.archCols + crest) * n + 2]) crest = c
        var steepest = 0f
        for (c in 0 until crest) {
            val i = (r * scene.archCols + c) * n; val j = i + n
            val run = kotlin.math.abs(kotlin.math.abs(a[j]) - kotlin.math.abs(a[i])).coerceAtLeast(1e-5f)
            steepest = maxOf(steepest, (a[j + 2] - a[i + 2]) / run)
        }
        return floatArrayOf(a[(r * scene.archCols + crest) * n + 2] - a[r * scene.archCols * n + 2], steepest)
    }

    @Test
    fun innerLabiaInnerFacesRiseAsSlopesNotCliffs() {
        val hoodState = hoodWith(VulvaRealism(smoothInnerLabia = true))
        val scene = VulvaAnatomySceneMesh()
        scene.update(hoodState, includeLithotomyBody = true)
        for (s in floatArrayOf(0.35f, 0.55f)) {
            val l = innerFace(scene, -s)
            val r = innerFace(scene, s)
            assertTrue("left inner face at |s|=$s too steep: ${l[1]}", l[1] <= 3.2f)
            assertTrue("right inner face at |s|=$s too steep: ${r[1]}", r[1] <= 3.2f)
            assertTrue("left/right height mismatch at |s|=$s: ${l[0]} vs ${r[0]}", l[0] / r[0] in 0.90f..1.12f)
        }
    }

    /** Steepest drop of the vestibule wall, and where it is steepest, on one side of one horizontal patch row. */
    private fun vestibuleWall(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState, y: Float, left: Boolean): FloatArray {
        val sign = if (left) -1f else 1f
        var steepest = 0f
        var at = 0f
        var x = 0.012f
        while (x < 0.064f) {
            val a = scene.evaluateVulvaDetailForTest(sign * x, y, st)[0]
            val b = scene.evaluateVulvaDetailForTest(sign * (x + 0.002f), y, st)[0]
            val slope = (b - a) / 0.002f
            if (slope > steepest) { steepest = slope; at = x }
            x += 0.002f
        }
        return floatArrayOf(steepest, at)
    }

    @Test
    fun vestibuleWallsSlopeAndWanderInsteadOfFormingAStraightCliff() {
        val hoodState = hoodWith(VulvaRealism(smoothInnerLabia = true))
        val scene = VulvaAnatomySceneMesh()
        val off = hoodState.copy(vulvaRealism = VulvaRealism())
        // Rows run from under the clitoris down to just above the vaginal opening, whose rim is its own feature.
        val ys = floatArrayOf(0.10f, 0.05f, 0.0f, -0.05f, -0.08f)
        for (left in listOf(true, false)) {
            val onWalls = ys.map { vestibuleWall(scene, hoodState, it, left) }
            val offWalls = ys.map { vestibuleWall(scene, off, it, left) }
            val onSteep = onWalls.maxOf { it[0] }
            val offSteep = offWalls.maxOf { it[0] }
            val onWander = onWalls.maxOf { it[1] } - onWalls.minOf { it[1] }
            val offWander = offWalls.maxOf { it[1] } - offWalls.minOf { it[1] }
            assertTrue("left=$left wall steepness off=$offSteep on=$onSteep", onSteep <= 0.70f * offSteep)
            assertTrue("left=$left wall wander off=$offWander on=$onWander", onWander >= offWander + 0.004f)
        }
    }

    /**
     * Relief of the rim around the vaginal opening (a vertical slit, half-axes 0.024 x 0.118 at rest, centred at
     * y = -0.21) along [n] directions: the ring's height at 1.04 of the slit's radius above the mean of the surface
     * just inside (0.84) and just outside (1.24) it, so the slope the opening sits on cancels out.
     */
    private fun introitusRim(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState, n: Int): FloatArray = FloatArray(n) { k ->
        val a = (2.0 * Math.PI * k / n).toFloat()
        val ca = kotlin.math.cos(a); val sa = kotlin.math.sin(a)
        fun z(r: Float) = scene.evaluateVulvaDetailForTest(0.024f * r * ca, -0.21f + 0.118f * r * sa, st)[0]
        z(1.04f) - 0.5f * (z(0.84f) + z(1.24f))
    }

    @Test
    fun anusDetailIsASoftFunnelWithoutTheEvenMeshStar() {
        val scene = VulvaAnatomySceneMesh()
        val on = hoodWith(VulvaRealism(analDetail = true))
        val cy = anusCenterYFor(on)
        fun sample(st: VulvaDeformationState, r: Float, a: Double) =
            scene.evaluateVulvaDetailForTest((0.072 * r * Math.cos(a)).toFloat(), cy + (0.084 * r * Math.sin(a)).toFloat(), st)
        fun ring(st: VulvaDeformationState, r: Float) = FloatArray(44) { sample(st, r, 2.0 * Math.PI * it / 44)[0] }
        // The shipped anus carves an even eleven-fold star into a mesh too coarse to hold it. The detail switch
        // draws its uneven creases per pixel instead, so the mesh ring no longer carries that one harmonic.
        val starOff = harmonicShare(ring(hoodBase, 0.5f), 11)
        val starOn = harmonicShare(ring(on, 0.5f), 11)
        assertTrue("mesh star: off=$starOff on=$starOn", starOn < 0.5f * starOff)
        // A soft funnel: the centre sits below the cushion around it, and AO and pigment gather at the centre.
        val centre = sample(on, 0f, 0.0)
        val cushion = ring(on, 0.6f).average().toFloat()
        assertTrue("centre ${centre[0]} must sit below the cushion $cushion", centre[0] < cushion - 0.01f)
        val outer = sample(on, 1.6f, 1.0)
        assertTrue("AO must deepen toward the centre", centre[3] < outer[3])
        assertTrue("pigment must gather at the centre", centre[4] > outer[4])
    }

    /** Share of the rim's height variation carried by its [h]-lobe harmonic (1 = one pure sine). */
    private fun harmonicShare(z: FloatArray, h: Int): Float {
        val n = z.size
        val mean = z.average()
        var total = 0.0
        for (v in z) total += (v - mean) * (v - mean)
        var c = 0.0; var s = 0.0
        for (k in 0 until n) { val a = 2.0 * Math.PI * h * k / n; c += (z[k] - mean) * Math.cos(a); s += (z[k] - mean) * Math.sin(a) }
        return (2.0 * (c * c + s * s) / n / total).toFloat()
    }

    private fun strongestHarmonicShare(z: FloatArray): Float = (1 until z.size / 2).maxOf { harmonicShare(z, it) }

    @Test
    fun theRimAroundTheOpeningIsIrregularTissueNotOneEvenWave() {
        val hoodState = hoodWith(VulvaRealism(openingDetail = true))
        val scene = VulvaAnatomySceneMesh()
        val off = hoodState.copy(vulvaRealism = VulvaRealism())
        val rimOn = introitusRim(scene, hoodState, 48)
        val rimOff = introitusRim(scene, off, 48)
        fun spread(z: FloatArray) = z.max() - z.min()
        // Off, one 6-lobe wave carries about half the rim's variation; on, no single wave should dominate.
        assertTrue("on rim is irregular: strongest ${strongestHarmonicShare(rimOn)}, 6-lobe ${harmonicShare(rimOn, 6)}",
            strongestHarmonicShare(rimOn) < 0.45f && harmonicShare(rimOn, 6) < 0.25f)
        assertTrue("on rim still has relief: ${spread(rimOn)}", spread(rimOn) > 0.6f * spread(rimOff))
    }

    @Test
    fun aHollowSitsBetweenTheOpeningAndTheFourchette() {
        val hoodState = hoodWith(VulvaRealism(openingDetail = true))
        val scene = VulvaAnatomySceneMesh()
        // The surface climbs from the opening's lower rim (y = -0.335) to the fourchette (y = -0.445); the hollow is
        // how far the midline dips below the straight line between them.
        fun hollowDepth(st: VulvaDeformationState): Float {
            val zTop = scene.evaluateVulvaDetailForTest(0f, -0.335f, st)[0]
            val zBottom = scene.evaluateVulvaDetailForTest(0f, -0.445f, st)[0]
            var deepest = 0f
            var y = -0.345f
            while (y > -0.44f) {
                val chord = zTop + (zBottom - zTop) * ((-0.335f - y) / 0.11f)
                deepest = maxOf(deepest, chord - scene.evaluateVulvaDetailForTest(0f, y, st)[0])
                y -= 0.005f
            }
            return deepest
        }
        val dOn = hollowDepth(hoodState)
        val dOff = hollowDepth(hoodState.copy(vulvaRealism = VulvaRealism()))
        assertTrue("hollow below the opening: off=$dOff on=$dOn", dOn > 0.006f && dOn > dOff + 0.004f)
    }

    @Test
    fun aHardSidewaysPullStretchesTheVestibuleEvenlyInsteadOfSmearingIt() {
        val hoodState = hoodWith(VulvaRealism(pullUnderFinger = true))
        val scene = VulvaAnatomySceneMesh()
        val pulled = hoodState.copy(leftPullX = -0.085f, leftPullY = 0f, leftPullAnchorY = 0.05f)
        // Walking out from the midline, the skin shown must come from further and further out (never doubling back),
        // and must be the skin that the pull actually carries to that spot.
        var last = Float.POSITIVE_INFINITY
        var x = -0.002f
        while (x > -0.12f) {
            val src = scene.labiaPullSourceForTest(x, 0.05f, pulled)
            assertTrue("source doubles back at x=$x: ${src[0]} after $last", src[0] < last)
            val back = scene.labiaPullForwardForTest(src[0], src[1], pulled)
            assertTrue("x=$x: source ${src[0]} is carried to ${back[0]}", kotlin.math.abs(back[0] - x) < 0.0015f && kotlin.math.abs(back[1] - 0.05f) < 0.0015f)
            last = src[0]
            x -= 0.003f
        }
    }

    /** Lowest Jacobian determinant of the pull's forward map over one side of the patch (x0 in ±[0.002, 0.5]). */
    private fun minPullJacobian(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState, left: Boolean): Float {
        val h = 1e-3f
        var minDet = Float.POSITIVE_INFINITY
        var y0 = -0.56f
        while (y0 <= 0.34f) {
            var ax = 0.002f
            while (ax <= 0.5f) {
                val x0 = if (left) -ax else ax
                val xp = scene.labiaPullForwardForTest(x0 + h, y0, st)
                val xm = scene.labiaPullForwardForTest(x0 - h, y0, st)
                val yp = scene.labiaPullForwardForTest(x0, y0 + h, st)
                val ym = scene.labiaPullForwardForTest(x0, y0 - h, st)
                val det = ((xp[0] - xm[0]) * (yp[1] - ym[1]) - (xp[1] - xm[1]) * (yp[0] - ym[0])) / (4f * h * h)
                if (det < minDet) minDet = det
                ax += 0.005f
            }
            y0 += 0.005f
        }
        return minDet
    }

    @Test
    fun noAllowedPullFoldsTheSkinOverItself() {
        val scene = VulvaAnatomySceneMesh()
        val base = hoodWith(VulvaRealism(pullUnderFinger = true))
        var worst = Float.POSITIVE_INFINITY
        var worstAt = ""
        for (k in 0 until 24) {
            val a = k * (2f * Math.PI.toFloat() / 24f)
            val dx = kotlin.math.cos(a)
            val dy = kotlin.math.sin(a)
            // One huge drag lands exactly on the limit in that direction (elasticity off: the most reach there is).
            val l = vulvaPullStep(0f, 0f, dx, dy, 0f, -1f)
            val r = vulvaPullStep(0f, 0f, dx, dy, 0f, 1f)
            for (anchor in floatArrayOf(-0.44f, -0.15f, 0.10f, 0.22f)) {
                val detL = minPullJacobian(scene, base.copy(leftPullX = l[0], leftPullY = l[1], leftPullAnchorY = anchor), true)
                val detR = minPullJacobian(scene, base.copy(rightPullX = r[0], rightPullY = r[1], rightPullAnchorY = anchor), false)
                if (detL < worst) { worst = detL; worstAt = "left pull (${l[0]}, ${l[1]}) anchor $anchor" }
                if (detR < worst) { worst = detR; worstAt = "right pull (${r[0]}, ${r[1]}) anchor $anchor" }
            }
        }
        assertTrue("the skin folds over itself: min Jacobian $worst at $worstAt", worst >= 0.35f)
    }

    @Test
    fun upAndDownPullReachesLessThanSidewaysAndDragsStiffer() {
        for (res in floatArrayOf(0f, 0.30f, 0.57f)) {
            val reach = vulvaPullReach(res)
            assertTrue("vertical reach ${reach[2]} vs outward ${reach[0]} at $res",
                reach[2] >= 0.35f * reach[0] && reach[2] <= 0.85f * reach[0])
            assertTrue("inward reach ${reach[1]} is the smallest sideways", reach[1] < reach[0])
            // One huge drag lands exactly on the limit, and never past it.
            assertEquals(reach[2], vulvaPullStep(0f, 0f, 0f, 1f, res, -1f)[1], 1e-6f)
            assertEquals(-reach[0], vulvaPullStep(0f, 0f, -1f, 0f, res, -1f)[0], 1e-6f)
            assertEquals(reach[0], vulvaPullStep(0f, 0f, 1f, 0f, res, 1f)[0], 1e-6f)
            assertEquals(reach[1], vulvaPullStep(0f, 0f, 1f, 0f, res, -1f)[0], 1e-6f)
        }
        // The same finger travel moves the tissue less up/down than sideways, and it stiffens faster.
        val side = vulvaPullDragDelta(0.01f, 0f, 1f)
        val vert = vulvaPullDragDelta(0f, -0.01f, 1f)
        assertTrue("finger up drags the tissue up: ${vert[1]}", vert[1] > 0f && vert[0] == 0f)
        var s = floatArrayOf(0f, 0f)
        var v = floatArrayOf(0f, 0f)
        val firstS = vulvaPullStep(0f, 0f, side[0], side[1], 0f, 1f)[0]
        val firstV = vulvaPullStep(0f, 0f, vert[0], vert[1], 0f, 1f)[1]
        assertTrue("first vertical step $firstV vs sideways $firstS", firstV <= 0.95f * firstS)
        var lastS = 0f
        var lastV = 0f
        repeat(10) {
            val ns = vulvaPullStep(s[0], s[1], side[0], side[1], 0f, 1f)
            val nv = vulvaPullStep(v[0], v[1], vert[0], vert[1], 0f, 1f)
            lastS = ns[0] - s[0]; lastV = nv[1] - v[1]
            s = ns; v = nv
        }
        assertTrue("vertical stiffens faster: ${lastV / firstV} vs ${lastS / firstS}", lastV / firstV < lastS / firstS)
    }

    @Test
    fun pullStiffensSteadilyAndFollowsElasticity() {
        for (res in floatArrayOf(0f, 0.57f)) {
            val reach = vulvaPullReach(res)
            val first = -vulvaPullStep(0f, 0f, -0.002f, 0f, res, -1f)[0]
            assertEquals("the first step follows the finger", 0.002f, first, 1e-7f)
            var p = floatArrayOf(0f, 0f)
            var lastStep = first
            var stepAt40 = Float.NaN
            repeat(400) {
                val next = vulvaPullStep(p[0], p[1], -0.002f, 0f, res, -1f)
                val step = p[0] - next[0]
                assertTrue("steps never grow: $step after $lastStep", step <= lastStep + 1e-7f)
                if (stepAt40.isNaN() && -next[0] >= 0.4f * reach[0]) stepAt40 = step
                lastStep = step
                p = next
            }
            assertTrue("at 40% of the reach the step $stepAt40 is well under the first $first", stepAt40 <= 0.75f * first)
            assertTrue("never past the reach: ${-p[0]} vs ${reach[0]}", -p[0] <= reach[0] + 1e-6f)
        }
        val soft = vulvaPullReach(0f)
        val stiff = vulvaPullReach(0.57f)
        for (i in 0..2) assertTrue("stiffer tissue reaches less (${stiff[i]} vs ${soft[i]})", stiff[i] < soft[i])
        assertEquals("letting go back toward rest is not resisted", -0.015f, vulvaPullStep(-0.02f, 0f, 0.005f, 0f, 0.57f, -1f)[0], 1e-6f)
    }

    /** Depth of the vaginal opening below its rim, and its width at half that depth, across y = -0.21. */
    private fun openingProfile(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): FloatArray {
        val n = 241
        val dz = FloatArray(n) { i -> scene.evaluateVulvaDetailForTest(-0.12f + 0.24f * i / (n - 1), -0.21f, st)[0] }
        var deepest = 0
        for (i in 1 until n) if (dz[i] < dz[deepest]) deepest = i
        // The rim: walking out from the deepest point, the first local high on each side.
        var a = deepest; while (a > 0 && dz[a - 1] >= dz[a]) a--
        var b = deepest; while (b < n - 1 && dz[b + 1] >= dz[b]) b++
        val depth = minOf(dz[a], dz[b]) - dz[deepest]
        val half = dz[deepest] + depth * 0.5f
        var l = deepest; while (l > 0 && dz[l - 1] < half) l--
        var r = deepest; while (r < n - 1 && dz[r + 1] < half) r++
        return floatArrayOf(depth, (r - l + 1) * 0.24f / (n - 1))
    }

    private fun spreadFully(st: VulvaDeformationState) = st.copy(leftOuter = 1f, rightOuter = 1f, leftInner = 1f, rightInner = 1f)

    /** How far the opening's lowest point (within 1 mm of the midline) sits below the floor 0.03 out to the sides, at y = -0.21. */
    private fun openingDip(scene: VulvaAnatomySceneMesh, st: VulvaDeformationState): Float {
        val low = (-10..10).minOf { scene.evaluateVulvaDetailForTest(it * 0.001f, -0.21f, st)[0] }
        val side = minOf(scene.evaluateVulvaDetailForTest(-0.03f, -0.21f, st)[0], scene.evaluateVulvaDetailForTest(0.03f, -0.21f, st)[0])
        return side - low
    }

    @Test
    fun aClosedOpeningIsAShutSlitThatOnlyPartsALittleWhenSpread() {
        val scene = VulvaAnatomySceneMesh()
        for (others in listOf(VulvaRealism(), VulvaRealism.ALL)) {
            val closed = hoodWith(others.copy(closedOpening = true, vaginalCanal = false))
            val gaping = hoodWith(others.copy(closedOpening = false, vaginalCanal = false))
            // At rest the sides meet: a shallow crease nearly flush with the floor, not a pit.
            val shut = openingDip(scene, closed)
            val hole = openingDip(scene, gaping)
            // (0.03 out takes in the vestibule's own curve as well, about 3 mm of it.)
            assertTrue("shut, the opening is only a shallow dip ($shut)", shut <= 0.045f)
            assertTrue("shut, it is far shallower than the gaping opening ($shut vs $hole)", shut < 0.25f * hole)
            // Spread, it parts a little: deeper than shut, but far short of the gaping opening.
            val open = openingProfile(scene, spreadFully(closed))
            val gOpen = openingProfile(scene, spreadFully(gaping))
            assertTrue("spread, it parts a little (${open[0]} vs shut $shut)", open[0] > shut)
            // (Opened up somewhat when spread on request: about half the gaping depth, where it was under 40%.)
            assertTrue("spread, it stays far shallower than gaping (${open[0]} vs ${gOpen[0]})", open[0] < 0.55f * gOpen[0])
            assertTrue("spread, it stays far narrower than gaping (${open[1]} vs ${gOpen[1]})", open[1] < 0.6f * gOpen[1])
            val gRest = openingProfile(scene, gaping)
            assertTrue("without the switch the opening still gapes: ${gOpen[1] / gRest[1]}x", gOpen[1] >= 2f * gRest[1])
        }
    }

    @Test
    fun aShallowerVestibuleRaisesTheFloorAndSoftensItsSides() {
        val scene = VulvaAnatomySceneMesh()
        val on = hoodWith(VulvaRealism.DEFAULT)
        val off = hoodWith(VulvaRealism.DEFAULT.copy(shallowVestibule = false))
        fun z(x: Float, y: Float, s: VulvaDeformationState) = scene.sampleBodySurfaceZForTest(x, y, s)
        fun steepest(y: Float, s: VulvaDeformationState) = (0 until 16).maxOf { i ->
            val x = 0.02f + i * 0.0025f
            (z(x + 0.0025f, y, s) - z(x, y, s)) / 0.0025f
        }
        for (y in floatArrayOf(0.05f, -0.05f, -0.15f)) {
            assertTrue("the floor rises at y=$y (${z(0.015f, y, off)} -> ${z(0.015f, y, on)})", z(0.015f, y, on) > z(0.015f, y, off) + 0.010f)
            assertTrue("the sides slope more gently at y=$y (${steepest(y, off)} -> ${steepest(y, on)})", steepest(y, on) < 0.8f * steepest(y, off))
            assertEquals("the outer labia stay where they were at y=$y", z(0.14f, y, off), z(0.14f, y, on), 1e-4f)
        }
    }

    @Test
    fun aClosedOpeningStillLetsTheLabiaPart() {
        val scene = VulvaAnatomySceneMesh()
        val on = spreadFully(hoodWith(VulvaRealism(closedOpening = true)))
        val off = spreadFully(hoodWith(VulvaRealism()))
        // Where the labia part, each row's free edge (highest vertex in the inner half) is where it was.
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        scene.update(on, includeLithotomyBody = true)
        val a = scene.labiaHoodArchMesh.vertexData.copyOf()
        scene.update(off, includeLithotomyBody = true)
        val b = scene.labiaHoodArchMesh.vertexData
        var rows = 0
        for (r in 0 until scene.archRows) {
            val arcS = r.toFloat() / (scene.archRows - 1) * 2f - 1f
            // Mid-length only: toward the fourchette the labia's roots sit on the (now shallower) opening.
            if (kotlin.math.abs(arcS) !in 0.30f..0.70f) continue
            var ca = 0
            var cb = 0
            for (c in 0 until scene.archCols / 2) {
                if (a[(r * scene.archCols + c) * n + 2] > a[(r * scene.archCols + ca) * n + 2]) ca = c
                if (b[(r * scene.archCols + c) * n + 2] > b[(r * scene.archCols + cb) * n + 2]) cb = c
            }
            val ia = (r * scene.archCols + ca) * n
            val ib = (r * scene.archCols + cb) * n
            assertEquals("row $r free edge x", b[ib], a[ia], 1e-4f)
            assertEquals("row $r free edge z", b[ib + 2], a[ia + 2], 1e-4f)
            rows++
        }
        assertTrue(rows > 20)
        // And the outer skin beside the vestibule (beyond the reach of even the gaping opening) spreads the same.
        for (x in floatArrayOf(-0.36f, -0.30f, 0.30f, 0.36f)) {
            assertEquals(scene.evaluateVulvaDetailForTest(x, -0.05f, off)[0], scene.evaluateVulvaDetailForTest(x, -0.05f, on)[0], 1e-4f)
        }
    }

    // ---- Beta: vaginal canal ----

    private val canalOpen = hoodBase.copy(
        vulvaRealism = VulvaRealism.DEFAULT.copy(vaginalCanal = true, closedOpening = false),
        leftOuter = 1f, rightOuter = 1f, leftInner = 1f, rightInner = 1f
    )

    /** (x, y, z) of canal vertex [col] in [row]. */
    private fun canalVertex(scene: VulvaAnatomySceneMesh, row: Int, col: Int): FloatArray {
        val i = (row * VulvaAnatomySceneMesh.CANAL_COLS + col) * DynamicGlMesh.FLOATS_PER_VERTEX
        val d = scene.vaginalCanalMesh.vertexData
        return floatArrayOf(d[i], d[i + 1], d[i + 2])
    }

    private fun insideCut(scene: VulvaAnatomySceneMesh, x: Float, y: Float): Float {
        val c = scene.vaginalCanalCut
        val qx = (x - c[2]) / c[0]
        val qy = (y - VulvaAnatomySceneMesh.CANAL_OPENING_Y) / c[1]
        return qx * qx + qy * qy
    }

    @Test
    fun vaginalCanalIsAnOnByDefaultBetaThatLeavesTheShapeAlone() {
        assertTrue(VulvaRealism.DEFAULT.vaginalCanal)
        val scene = VulvaAnatomySceneMesh()
        val off = canalOpen.copy(vulvaRealism = canalOpen.vulvaRealism.copy(vaginalCanal = false))
        scene.update(off, includeLithotomyBody = true)
        assertFalse(scene.vaginalCanalVisible)
        assertFalse(scene.vaginalCanalMesh in scene.blossomSkinMeshes)
        assertEquals(0f, scene.vaginalCanalCut[0], 0f)
        val shapes = listOf(scene.blossomVulvaPatchMesh, scene.labiaHoodArchMesh, scene.glansMesh).map { m ->
            val d = m.vertexData
            FloatArray(d.size / DynamicGlMesh.FLOATS_PER_VERTEX * 3) { d[it / 3 * DynamicGlMesh.FLOATS_PER_VERTEX + it % 3] }
        }

        scene.update(canalOpen, includeLithotomyBody = true)
        assertTrue(scene.vaginalCanalVisible)
        val skin = scene.blossomSkinMeshes
        assertEquals("the canal draws right after the vestibule it opens from",
            skin.indexOf(scene.blossomVulvaPatchMesh) + 1, skin.indexOf(scene.vaginalCanalMesh))
        assertTrue(scene.vaginalCanalCut[0] > 0f && scene.vaginalCanalCut[1] > 0f)
        listOf(scene.blossomVulvaPatchMesh, scene.labiaHoodArchMesh, scene.glansMesh).forEachIndexed { k, m ->
            val d = m.vertexData
            val now = FloatArray(d.size / DynamicGlMesh.FLOATS_PER_VERTEX * 3) { d[it / 3 * DynamicGlMesh.FLOATS_PER_VERTEX + it % 3] }
            assertArrayEquals("mesh $k: the canal must not move the vulva", shapes[k], now, 0f)
        }

        scene.update(off, includeLithotomyBody = true)
        assertFalse(scene.vaginalCanalMesh in scene.blossomSkinMeshes)
        assertEquals(0f, scene.vaginalCanalCut[0], 0f)
    }

    @Test
    fun theCanalMouthSitsJustUnderTheCutOpening() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(canalOpen, includeLithotomyBody = true)
        for (c in 0 until VulvaAnatomySceneMesh.CANAL_SEGMENTS) {
            val v = canalVertex(scene, 1, c)
            assertEquals("entry ring lies on the cut ellipse", 1f, insideCut(scene, v[0], v[1]), 1e-3f)
            val surface = scene.sampleBodySurfaceZForTest(v[0], v[1], canalOpen)
            assertEquals("entry ring hugs the vestibule surface", surface - VulvaAnatomySceneMesh.CANAL_SURFACE_GAP, v[2], 1e-3f)
        }
    }

    @Test
    fun theCanalRunsBackBehindTheVestibuleToADeepVault() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(canalOpen, includeLithotomyBody = true)
        val mouthZ = (0 until VulvaAnatomySceneMesh.CANAL_SEGMENTS).maxOf { canalVertex(scene, 1, it)[2] }
        var deepest = Float.MAX_VALUE
        for (row in 0 until VulvaAnatomySceneMesh.CANAL_ROWS) for (c in 0 until VulvaAnatomySceneMesh.CANAL_SEGMENTS) {
            val v = canalVertex(scene, row, c)
            deepest = minOf(deepest, v[2])
            if (insideCut(scene, v[0], v[1]) > 1.001f) {
                assertTrue("row $row col $c pokes through the skin",
                    v[2] < scene.sampleBodySurfaceZForTest(v[0], v[1], canalOpen) - 0.002f)
            }
        }
        assertTrue("canal reaches about 7 cm in (depth ${mouthZ - deepest})", mouthZ - deepest > 0.4f)
    }

    @Test
    fun aGapingOpeningShowsAWiderCanal() {
        val scene = VulvaAnatomySceneMesh()
        fun midLumen(st: VulvaDeformationState): Float {
            scene.update(st, includeLithotomyBody = true)
            val row = 2 + VulvaAnatomySceneMesh.CANAL_TUBE_RINGS / 2
            val ys = (0 until VulvaAnatomySceneMesh.CANAL_SEGMENTS).map { canalVertex(scene, row, it)[1] }
            return ys.max() - ys.min()
        }
        val rest = midLumen(canalOpen.copy(leftOuter = 0f, rightOuter = 0f, leftInner = 0f, rightInner = 0f))
        val gaping = midLumen(canalOpen)
        val closed = midLumen(canalOpen.copy(vulvaRealism = canalOpen.vulvaRealism.copy(closedOpening = true)))
        assertTrue("spread opening widens the canal ($rest -> $gaping)", gaping > rest * 1.5f)
        assertTrue("closed opening keeps it a slit ($closed vs $gaping)", closed < gaping * 0.6f)
    }

    @Test
    fun theCanalCutIsAThinSlitWhenShutAndOpensWithTheGape() {
        val scene = VulvaAnatomySceneMesh()
        fun cut(spread: Float, closed: Boolean): FloatArray {
            val st = canalOpen.copy(
                vulvaRealism = canalOpen.vulvaRealism.copy(closedOpening = closed),
                leftOuter = spread, rightOuter = spread, leftInner = spread, rightInner = spread
            )
            scene.update(st, includeLithotomyBody = true)
            return scene.vaginalCanalCut.copyOf()
        }
        val shut = cut(0f, false)
        assertTrue("shut, the cut is a thin slit (${shut[0]} wide, ${shut[1]} long)", shut[0] < 0.008f && shut[0] < 0.15f * shut[1])
        var prev = shut[0]
        for (sp in floatArrayOf(0.1f, 0.2f, 0.35f, 0.6f, 1f)) {
            val w = cut(sp, false)[0]
            assertTrue("the cut widens with the gape (spread $sp: $prev -> $w)", w >= prev)
            prev = w
        }
        assertTrue("gaping, the cut is the whole opening ($prev vs shut ${shut[0]})", prev > 5f * shut[0])
        val closedSpread = cut(1f, true)[0]
        assertTrue("with the closed opening a full spread parts it only a little ($closedSpread)", closedSpread > shut[0] && closedSpread < 0.4f * prev)
    }

    @Test
    fun smoothClitoralHoodEliminatesMidlineStepAndSoftensGlansDrape() {
        val scene = VulvaAnatomySceneMesh()
        val off = hoodWith(VulvaRealism(hoodedClitoris = true, naturalHood = true))
        val on = hoodWith(VulvaRealism(hoodedClitoris = true, naturalHood = true, smoothClitoralHood = true))
        val n = DynamicGlMesh.FLOATS_PER_VERTEX
        val midLo = (scene.archRows - 1) / 2
        val midHi = scene.archRows / 2

        fun maxMidJump(st: VulvaDeformationState): Float {
            scene.update(st, includeLithotomyBody = true)
            val d = scene.labiaHoodArchMesh.vertexData
            var best = 0f
            for (c in 0 until scene.archCols) {
                val i0 = (midLo * scene.archCols + c) * n
                val i1 = (midHi * scene.archCols + c) * n
                best = maxOf(best, abs(d[i1 + 2] - d[i0 + 2]))
            }
            return best
        }

        fun shoulderRoughness(st: VulvaDeformationState): Float {
            scene.update(st, includeLithotomyBody = true)
            val d = scene.labiaHoodArchMesh.vertexData
            val cCrest = (0 until scene.archCols).maxBy { d[(midLo * scene.archCols + it) * n + 2] }
            var sum = 0f
            var count = 0
            for (r in 1 until scene.archRows - 1) {
                val absS = abs(r.toFloat() / (scene.archRows - 1) * 2f - 1f)
                if (absS < 0.25f) {
                    val i0 = ((r - 1) * scene.archCols + cCrest) * n
                    val i1 = (r * scene.archCols + cCrest) * n
                    val i2 = ((r + 1) * scene.archCols + cCrest) * n
                    sum += abs(d[i2] - 2f * d[i1] + d[i0]) + abs(d[i2 + 1] - 2f * d[i1 + 1] + d[i0 + 1]) + abs(d[i2 + 2] - 2f * d[i1 + 2] + d[i0 + 2])
                    count++
                }
            }
            return sum / count.coerceAtLeast(1)
        }

        val jumpOff = maxMidJump(off)
        val jumpOn = maxMidJump(on)
        assertTrue("midline step reduced: off=$jumpOff on=$jumpOn", jumpOn < 0.0025f && jumpOn <= jumpOff)
        val roughOff = shoulderRoughness(off)
        val roughOn = shoulderRoughness(on)
        assertTrue("hood shoulder roughness reduced: off=$roughOff on=$roughOn", roughOn < roughOff)

        // Resting hood drapes over the upper glans; full retraction lifts the apex clear.
        scene.update(on, includeLithotomyBody = true)
        val gaRest = glansApex(scene)
        val hoodRestZ = archTopZ(scene, gaRest[0], gaRest[1] + 0.028f, 0.035f)
        assertTrue("resting smooth hood covers upper glans ($hoodRestZ vs glans ${gaRest[2]})", hoodRestZ > gaRest[2] - 0.008f)
        val retracted = on.copy(hoodRetract = 1f)
        scene.update(retracted, includeLithotomyBody = true)
        val dRet = scene.labiaHoodArchMesh.vertexData
        val retApexY = dRet[midLo * scene.archCols * n + 1]
        assertEquals("retracted hood apex follows hoodApexYFor", hoodApexYFor(retracted), retApexY, 0.025f)
        assertTrue("retracted hood lifts clear of rest", hoodApexYFor(retracted) > hoodApexYFor(on) + 0.03f)
    }

    @Test
    fun fleshyLabialContoursThickensInnerLabiaCrossSectionWithoutCrossingMidline() {
        val scene = VulvaAnatomySceneMesh()
        val off = hoodBase
        val on = hoodWith(VulvaRealism(fleshyLabialContours = true))
        val n = DynamicGlMesh.FLOATS_PER_VERTEX

        fun labiaThicknessAndCrest(st: VulvaDeformationState, left: Boolean): FloatArray {
            scene.update(st, includeLithotomyBody = true)
            val d = scene.labiaHoodArchMesh.vertexData
            val cStart = (0.15f * (scene.archCols - 1)).toInt()
            val cEnd = (0.70f * (scene.archCols - 1)).toInt()
            var areaSum = 0f
            var crestSum = 0f
            var rows = 0
            for (r in 0 until scene.archRows) {
                val arcS = r.toFloat() / (scene.archRows - 1) * 2f - 1f
                if ((arcS < 0f) != left || abs(arcS) !in 0.35f..0.72f) continue
                var rowArea = 0f
                var maxLift = 0f
                for (c in cStart..cEnd) {
                    val i = (r * scene.archCols + c) * n
                    val ground = scene.sampleBodySurfaceZForTest(d[i], d[i + 1], st)
                    val lift = (d[i + 2] - ground).coerceAtLeast(0f)
                    rowArea += lift
                    if (lift > maxLift) maxLift = lift
                    if (left) assertTrue("left labia must not cross midline at r=$r,c=$c: x=${d[i]}", d[i] <= 0.002f)
                    else assertTrue("right labia must not cross midline at r=$r,c=$c: x=${d[i]}", d[i] >= -0.002f)
                }
                areaSum += rowArea
                crestSum += maxLift
                rows++
            }
            return floatArrayOf(areaSum / rows, crestSum / rows)
        }

        val lOff = labiaThicknessAndCrest(off, true)
        val rOff = labiaThicknessAndCrest(off, false)
        val lOn = labiaThicknessAndCrest(on, true)
        val rOn = labiaThicknessAndCrest(on, false)
        assertTrue("left inner labia cross-section thickened: off=${lOff[0]} on=${lOn[0]}", lOn[0] > lOff[0] * 1.05f)
        assertTrue("right inner labia cross-section thickened: off=${rOff[0]} on=${rOn[0]}", rOn[0] > rOff[0] * 1.05f)
        val ratioOff = rOff[1] / lOff[1]
        val ratioOn = rOn[1] / lOn[1]
        assertTrue("right/left balance improved: off=$ratioOff on=$ratioOn", ratioOn >= ratioOff)

        // Default preset keeps outer labia single-crested with fleshy contours on.
        val defState = hoodWith(VulvaRealism(fullerOuterLabia = true, fleshyLabialContours = true))
        for (y in floatArrayOf(-0.20f, 0f, 0.10f)) {
            val dz = outerLabiaProfile(scene, defState, y)[0]
            assertEquals("y=$y preserves single outer crest", 1, localMaxima(dz))
        }
    }

    @Test
    fun organicVestibuleSoftensLongitudinalRidgeAndPreservesConcavity() {
        val scene = VulvaAnatomySceneMesh()
        val off = hoodWith(VulvaRealism(shallowVestibule = true))
        val on = hoodWith(VulvaRealism(shallowVestibule = true, organicVestibule = true))

        fun maxRadialCurvature(st: VulvaDeformationState, y: Float): Float {
            val samples = 27
            val zs = FloatArray(samples) { i -> scene.sampleBodySurfaceZForTest(0.015f + i * 0.003f, y, st) }
            var best = 0f
            for (i in 1 until samples - 1) best = maxOf(best, abs(zs[i + 1] - 2f * zs[i] + zs[i - 1]))
            return best
        }

        for (y in floatArrayOf(-0.05f, 0.02f)) {
            val curvOff = maxRadialCurvature(off, y)
            val curvOn = maxRadialCurvature(on, y)
            assertTrue("y=$y softens longitudinal ridge curvature: off=$curvOff on=$curvOn", curvOn < curvOff)
        }
        val zCenter = scene.sampleBodySurfaceZForTest(0f, -0.05f, on)
        val zMid = scene.sampleBodySurfaceZForTest(0.08f, -0.05f, on)
        val zOuter = scene.sampleBodySurfaceZForTest(0.16f, -0.05f, on)
        assertTrue("concavity preserved ($zCenter < $zMid < $zOuter)", zCenter < zMid - 0.005f && zCenter < zOuter - 0.02f)

        for (y in floatArrayOf(-0.15f, -0.05f, 0.02f, 0.055f)) {
            val diffOff = abs(scene.evaluateVulvaDetailForTest(-0.001f, y, off)[0] - scene.evaluateVulvaDetailForTest(0.001f, y, off)[0])
            val diffOn = abs(scene.evaluateVulvaDetailForTest(-0.001f, y, on)[0] - scene.evaluateVulvaDetailForTest(0.001f, y, on)[0])
            assertTrue("no added midline discontinuity at y=$y: off=$diffOff on=$diffOn", diffOn <= diffOff + 1e-4f)
            if (y >= 0f) assertTrue("upper vestibule floor stays smooth across midline at y=$y: $diffOn", diffOn < 5e-4f)
        }
    }

    @Test
    fun seamlessTransitionsMatchesMedialRootNormalsAndMaterials() {
        val scene = VulvaAnatomySceneMesh()
        val off = hoodWith(VulvaRealism(seamlessInnerLabia = true))
        val on = hoodWith(VulvaRealism(seamlessInnerLabia = true, seamlessTransitions = true))
        val n = DynamicGlMesh.FLOATS_PER_VERTEX

        fun rootAlignment(st: VulvaDeformationState): FloatArray {
            // Check normals with lithotomy body and material alignment against patch surface detail.
            scene.update(st, includeLithotomyBody = false)
            val d = scene.labiaHoodArchMesh.vertexData
            val eps = 0.004f
            var dotSum = 0f
            var maxMatDiff = 0f
            var count = 0
            for (r in 0 until scene.archRows) {
                val arcS = r.toFloat() / (scene.archRows - 1) * 2f - 1f
                if (abs(arcS) !in 0.30f..0.75f) continue
                val i = r * scene.archCols * n
                val x = d[i]; val y = d[i + 1]
                val dzdx = (scene.sampleBodySurfaceZForTest(x + eps, y, st) - scene.sampleBodySurfaceZForTest(x - eps, y, st)) / (2f * eps)
                val dzdy = (scene.sampleBodySurfaceZForTest(x, y + eps, st) - scene.sampleBodySurfaceZForTest(x, y - eps, st)) / (2f * eps)
                val bLen = kotlin.math.sqrt(dzdx * dzdx + dzdy * dzdy + 1f)
                val dot = ((-dzdx * d[i + 3] - dzdy * d[i + 4] + d[i + 5]) / bLen).coerceIn(-1f, 1f)
                dotSum += dot
                val floor = scene.evaluateVulvaDetailForTest(x, y, st)
                for (ch in 0 until 4) {
                    maxMatDiff = maxOf(maxMatDiff, abs(d[i + 6 + ch] - floor[1 + ch]))
                }
                count++
            }
            return floatArrayOf(dotSum / count, maxMatDiff)
        }

        val aOff = rootAlignment(off)
        val aOn = rootAlignment(on)
        assertTrue("medial root normal alignment improved: off=${aOff[0]} on=${aOn[0]}", aOn[0] > aOff[0] && aOn[0] > 0.94f)
        assertTrue("medial root material match improved: off=${aOff[1]} on=${aOn[1]}", aOn[1] < aOff[1] && aOn[1] < 0.05f)

        // Basal glans tapers AO and wetness relative to the exposed tip.
        scene.update(on, includeLithotomyBody = true)
        val gd = scene.glansMesh.vertexData
        val gCols = 36
        val gRows = gd.size / (n * gCols)
        var tipAo = 0f; var baseAo = 0f; var tipWet = 0f; var baseWet = 0f
        for (c in 0 until gCols) {
            for (r in 0..2) {
                val idx = (r * gCols + c) * n
                tipWet += gd[idx + 7]; tipAo += gd[idx + 8]
            }
            for (r in (gRows - 3) until gRows) {
                val idx = (r * gCols + c) * n
                baseWet += gd[idx + 7]; baseAo += gd[idx + 8]
            }
        }
        assertTrue("basal glans AO tapers ($baseAo < $tipAo)", baseAo < tipAo)
        assertTrue("basal glans wetness tapers ($baseWet < $tipWet)", baseWet < tipWet)
    }

    @Test
    fun theOnBackExamAngleTurnsTheSkinAndTheCanalInTheVertexShader() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        assertTrue(vs.contains("void tiltOnBack(inout vec3 p, inout vec3 n)"))
        assertTrue(vs.contains("if (uOnBackTilt.w > 0.5) tiltOnBack(pos, nrm);"))
        // After the all-fours warp (which is off on her back), before the world transform.
        assertTrue(vs.indexOf("tiltOnBack(pos, nrm);") > vs.indexOf("alignPelvis(pos, nrm);"))
        assertTrue(vs.indexOf("tiltOnBack(pos, nrm);") < vs.indexOf("vec4 worldPos = uModel * vec4(pos, 1.0);"))
        // The light rig turns with the skin by the angle each vertex turned, so the turned vulva keeps its shading.
        assertTrue(vs.indexOf("vTiltA = 0.0;") in 0 until vs.indexOf("tiltOnBack(pos, nrm);"))
        val fs = VulvaGlTextureView.FRAGMENT_SHADER
        assertTrue(fs.contains("varying float vTiltA;"))
        for (light in listOf("Lkey", "Lfill", "Lrim")) assertTrue(light, fs.contains("$light.yz = tiltR * $light.yz;"))
    }

    @Test
    fun shaderRefinementsExposeIndependentUniformsAndPreserveSkinDetailContracts() {
        val fs = VulvaGlTextureView.FRAGMENT_SHADER
        assertTrue("declares uVulvaRefine uniform", fs.contains("uniform vec4 uVulvaRefine;"))
        assertTrue("declares uHoodApexY uniform", fs.contains("uniform float uHoodApexY;"))
        for (comp in listOf("uVulvaRefine.x", "uVulvaRefine.y", "uVulvaRefine.z", "uVulvaRefine.w")) {
            assertTrue("uses $comp in shader", fs.contains(comp))
        }
        assertFalse("shader contains unexpanded Kotlin template", fs.contains("\${"))

        val validator = File("/usr/bin/glslangValidator")
        if (validator.canExecute()) {
            val variants = listOf(
                "cutout" to fs,
                "opaque_skin" to VulvaGlTextureView.FRAGMENT_SHADER_OPAQUE_SKIN,
                "opaque_non_skin" to VulvaGlTextureView.FRAGMENT_SHADER_OPAQUE_NON_SKIN
            )
            for ((label, src) in variants) {
                val tmp = File.createTempFile("blossom_frag_${label}_", ".frag")
                try {
                    tmp.writeText("#version 100\n$src")
                    val proc = ProcessBuilder(validator.absolutePath, "-S", "frag", tmp.absolutePath)
                        .redirectErrorStream(true)
                        .start()
                    val out = proc.inputStream.bufferedReader().readText()
                    val code = proc.waitFor()
                    assertEquals("glslangValidator GLSL ES 1.00 ($label) failed:\n$out", 0, code)
                } finally {
                    tmp.delete()
                }
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
// AI Studio sync refresh 2 2026-12-22
