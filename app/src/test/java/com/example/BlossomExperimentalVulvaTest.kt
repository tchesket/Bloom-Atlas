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
import com.example.ui.components.VULVA_LABIA_PULL_MAX
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Beta Lab "Vulva realism" switches. Every switch is off by default and, while off, every vulva mesh must be
 * bit-identical to the default state's. Each test turns on only the switch it is about.
 */
class BlossomExperimentalVulvaTest {

    @Test
    fun realismSwitchesAreOffByDefaultAndAllOffClearsThem() {
        assertEquals(VulvaRealism(), VulvaDeformationState().vulvaRealism)
        assertEquals(0, VulvaRealism().enabledCount)
        assertEquals(10, VulvaRealism.ALL.enabledCount)
        val session = BlossomViewportSessionState()
        assertEquals(VulvaRealism(), session.vulvaRealism)
        session.vulvaRealism = VulvaRealism.ALL
        session.disableAllBetaToggles()
        assertEquals("All off must clear every realism switch", VulvaRealism(), session.vulvaRealism)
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
    fun allSwitchesMatchTheOldExperimentalVulva() {
        val scene = VulvaAnatomySceneMesh()
        // Recorded from the single "Experimental vulva" switch before it was split (commit e84dd44).
        val old = doubleArrayOf(266028.70367010875, 274940.614839977, 266950.07074129203, 266318.2921546711, 269206.3206213043, 268165.00314169005)
        val split = hoodWith(VulvaRealism.ALL.copy(closedOpening = false))
        characterisationStates(split).forEachIndexed { k, st ->
            val got = meshFingerprint(scene, st)
            assertEquals("state $k: every switch on must equal the old experimental vulva", old[k], got, abs(old[k]) * 1e-7)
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
            Triple("opening detail", VulvaRealism(openingDetail = true), hoodBase)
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
        val small = vulvaPullStep(0f, 0f, -0.01f, -0.02f)
        assertEquals(-0.01f, small[0], 1e-6f)
        assertEquals(-0.02f, small[1], 1e-6f)
        var p = floatArrayOf(0f, 0f)
        repeat(200) { p = vulvaPullStep(p[0], p[1], 0f, -0.01f) }
        assertEquals("pull stops at its limit", VULVA_LABIA_PULL_MAX, kotlin.math.hypot(p[0], p[1]), 1e-5f)
        val back = vulvaPullStep(p[0], p[1], 0f, 0.02f)
        assertEquals("pushing back is not resisted", p[1] + 0.02f, back[1], 1e-6f)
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
}
