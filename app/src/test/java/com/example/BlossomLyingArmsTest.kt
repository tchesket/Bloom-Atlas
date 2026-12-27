package com.example

import com.example.ui.components.BackArm
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeRoll
import com.example.ui.components.LyingBack
import com.example.ui.components.LyingBend
import com.example.ui.components.SitUpBend
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.withBackArm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Her arms on her back as her lower back bends ([LyingBend]): her hands stay on what they lie on, and nothing goes through the bed or her. */
class BlossomLyingArmsTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val sides = listOf(-1f, 1f)
    private val sitUps = listOf(0f, 1f)
    private val upper = BlossomArmIkRig.UPPER_ARM_LEN
    private val fore = BlossomArmIkRig.FOREARM_LEN
    private val backs = buildList {
        for (a in listOf(-30f, 0f, 20f)) for (l in listOf(-20f, 0f, 20f)) for (t in listOf(-20f, 0f, 20f)) add(LyingBack(a, l, t))
    }.filterNot { it.straight }
    private val few = listOf(LyingBack(20f, 0f, 0f), LyingBack(-30f, 0f, 0f), LyingBack(0f, 20f, 0f), LyingBack(0f, -20f, 10f), LyingBack(0f, 0f, 20f), LyingBack(10f, -10f, -15f))

    private fun vec(q: FloatArray) = BlossomArmIkRig.Vec3(q[0], q[1], q[2])

    /** Where a point of her arm, [p] as it is solved, is drawn. */
    private fun drawn(p: BlossomArmIkRig.Vec3, back: LyingBack?, sitUp: Float): BlossomArmIkRig.Vec3 {
        val q = floatArrayOf(p.x, p.y, p.z)
        LyingBend.of(back)?.chest(p.x, p.y, p.z, q)
        SitUpBend.upper(q[0], q[1], q[2], SitUpBend.ANGLE * sitUp, q)
        return vec(q)
    }

    /** How far above the bed (square to it, raised with her) that is. */
    private fun aboveBed(p: BlossomArmIkRig.Vec3, back: LyingBack?, sitUp: Float): Float {
        val d = drawn(p, back, sitUp); val q = FloatArray(3)
        SitUpBend.unbend(d.x, d.y, d.z, SitUpBend.ANGLE * sitUp, q)
        return q[2] - BlossomBodyBuilder.mattressSurfaceZ(q[1])
    }

    /** How far that is off her trunk and her head (0: on her skin or in her), wherever they have gone. */
    private fun offHer(p: BlossomArmIkRig.Vec3, back: LyingBack?): Float {
        val b = LyingBend.of(back)
        val q = floatArrayOf(p.x, p.y, p.z)
        if (b != null) { b.chest(p.x, p.y, p.z, q); b.unbend(q[0], q[1], q[2], q) }
        val trunk = if (q[1] < 4.9f) BlossomArmIkRig.evaluateTorsoOnlySdfApprox(q[0], q[1], q[2]) else 9f
        val h = floatArrayOf(p.x, p.y, p.z)
        b?.neck?.undo(p.x, p.y, p.z, h)
        var e = 0f
        for (c in 0..2) e += sq((h[c] - FreeRoll.HEAD[c]) / FreeRoll.HEAD_R[c])
        return min(trunk, (sqrt(e) - 1f) * 0.75f)
    }

    private fun sq(v: Float) = v * v

    private fun state(pose: BlossomArmPose, sitUp: Float = 0f, back: LyingBack? = null, progress: Float = 1f) = APP_DEFAULTS.copy(
        leftArmPose = pose, rightArmPose = pose, leftArmProgress = if (pose == BlossomArmPose.REST) 0f else progress,
        rightArmProgress = if (pose == BlossomArmPose.REST) 0f else progress, sitUp = sitUp, lyingBack = back)

    /** A hand on the bed or below her waist stays right there, one on her chest or her face goes with it. */
    @Test
    fun aReadyMadeHandStaysOnWhatItLiesOn() {
        for (pose in BlossomArmPose.entries) for (side in sides) {
            val lies = BlossomArmIkRig.liveBackArm(side, state(pose))
            for (back in backs) for (sitUp in sitUps) {
                val b = LyingBend.of(back)!!
                val now = BlossomArmIkRig.liveBackArm(side, state(pose, sitUp, back))
                val what = "$pose $side $back sitting up $sitUp"
                // The hand's middle, where it is carried from.
                val at = lies.poseHand.localToWorldPoint(0f, BlossomArmIkRig.SIT_UP_HAND_ANCHOR, 0f)
                val q = floatArrayOf(at.x, at.y, at.z)
                b.neck?.draw(q[0], q[1], q[2], q[0], q)
                b.bend(q[0], q[1], q[2], q)
                SitUpBend.bend(q[0], q[1], q[2], SitUpBend.ANGLE * sitUp, q)
                val off = drawn(now.poseHand.localToWorldPoint(0f, BlossomArmIkRig.SIT_UP_HAND_ANCHOR, 0f), back, sitUp) - vec(q)
                val straight = (now.wrist - now.shoulder).len() > (upper + fore) * 0.997f
                if (straight && at.y < SitUpBend.Y0) {
                    // Out of reach on the bed: it slides toward her head, no higher and no further out.
                    assertEquals(what, 0f, abs(off.x) + abs(off.z), 3e-3f)
                    assertTrue("$what ${off.y}", off.y in -1e-3f..2.2f)
                } else assertEquals("$what $off", 0f, off.len(), 3e-3f)
            }
        }
    }

    @Test
    fun herArmsKeepTheirBonesAndShoulders() {
        for (pose in BlossomArmPose.entries) for (side in sides) for (back in backs) for (sitUp in sitUps) {
            val s = BlossomArmIkRig.liveBackArm(side, state(pose, sitUp, back))
            val was = BlossomArmIkRig.liveBackArm(side, state(pose))
            assertEquals("$pose $back", (was.elbow - was.shoulder).len(), (s.elbow - s.shoulder).len(), 2e-3f)
            assertEquals("$pose $back", (was.wrist - was.elbow).len(), (s.wrist - s.elbow).len(), 2e-3f)
            assertEquals("her shoulder stays on her", 0f, (s.shoulder - was.shoulder).len(), 1e-5f)
            // Its frames go with its bones.
            assertEquals("$pose $back", 1f, s.poseUpper.axisY.dot((s.elbow - s.shoulder).normalized()), 2e-3f)
            assertEquals("$pose $back", 1f, s.poseForearm.axisY.dot((s.wrist - s.elbow).normalized()), 2e-3f)
        }
    }

    /** Ready-made or not, no elbow, forearm or hand goes into the bed or into her further than it was as she lay straight. */
    @Test
    fun aReadyMadeArmGoesThroughNothing() {
        val report = StringBuilder(); var bad = 0; var n = 0; var worstBed = 0f; var worstHer = 0f
        for (pose in BlossomArmPose.entries) for (side in sides) {
            val was = BlossomArmIkRig.liveBackArm(side, state(pose))
            fun along(s: BlossomArmIkRig.SideArmIkSolution, i: Int) = if (i <= 6) s.elbow + (s.wrist - s.elbow) * (i / 6f) else s.wrist + s.poseHand.axisY * (1.5f * (i - 6) / 4f)
            val deepest = min((1..6).minOf { offHer(along(was, it), null) }, 0.1f)
            for (back in backs) for (sitUp in sitUps) {
                val s = BlossomArmIkRig.liveBackArm(side, state(pose, sitUp, back))
                var bed = 0f; var her = 0f
                for (i in 0..10) {
                    val p = along(s, i); val p0 = along(was, i)
                    bed = max(bed, min(aboveBed(p0, null, 0f), if (i == 0) 0.35f else 0.18f) - aboveBed(p, back, sitUp))
                    if (i in 1..6) her = max(her, deepest - offHer(p, back))
                }
                // Her elbow may press into the bed as far as her back does, and sitting up alone lets her forearms sink a little into her belly.
                n++; worstBed = max(worstBed, bed); worstHer = max(worstHer, her)
                if (bed > 0.10f || her > 0.12f) { bad++; if (bad < 40) report.append("$pose $side $back sitting up $sitUp: %.2f into the bed, %.2f into her\n".format(bed, her)) }
            }
        }
        assertEquals("$bad of $n, worst $worstBed and $worstHer\n$report", 0, bad)
    }

    private fun everyArm(each: (FreeArm) -> Unit) {
        for (raise in listOf(-40f, -10f, 20f, 80f, 140f)) for (out in listOf(0f, 40f, 85f)) for (elbow in listOf(0f, 60f, 120f)) for (turn in listOf(-60f, 0f, 80f))
            each(FreeArm(raise, out, elbow, turn))
    }

    @Test
    fun whateverTheAnglesAFreeArmStaysOnTopOfTheBed() {
        val report = StringBuilder(); var bad = 0
        for (back in few) for (sitUp in sitUps) for (side in sides) everyArm { a ->
            val s = BlossomArmIkRig.solveBackArm(side, a, null, SitUpBend.ANGLE * sitUp, LyingBend.of(back))
            assertEquals("$a upper arm", upper, (s.elbow - s.shoulder).len(), 1e-3f)
            assertEquals("$a forearm", fore, (s.wrist - s.elbow).len(), 1e-3f)
            var low = aboveBed(s.elbow, back, sitUp) - 0.35f
            for (i in 0..5) low = min(low, aboveBed(s.wrist + s.poseHand.axisY * (1.5f * i / 5f), back, sitUp) - 0.18f)
            if (low < 0f) { bad++; if (bad < 20) report.append("$back sitting up $sitUp side $side $a: %.2f too low\n".format(-low)) }
        }
        assertEquals("$bad\n$report", 0, bad)
    }

    /** Out to the side and let down, either arm lies on the bed however she is turned: it does not float. */
    @Test
    fun anArmOutToTheSideLiesOnTheBed() {
        for (back in few) for (sitUp in sitUps) for (side in sides) {
            val s = BlossomArmIkRig.solveBackArm(side, FreeArm(0f, 85f, 0f), null, SitUpBend.ANGLE * sitUp, LyingBend.of(back))
            val e = aboveBed(s.elbow, back, sitUp); val w = aboveBed(s.wrist, back, sitUp)
            assertTrue("$back $sitUp $side elbow $e wrist $w", e < 0.42f && w < 0.32f)
        }
    }

    /** Turned in as far as it goes a free forearm comes to rest on her, where her bent body and head are. */
    @Test
    fun aFreeForearmStopsAtHerBodyAndHead() {
        val report = StringBuilder(); var bad = 0
        for (back in few) for (side in sides) everyArm { a ->
            if (a.turnDeg <= 0f) return@everyArm
            val s = BlossomArmIkRig.solveBackArm(side, a, null, 0f, LyingBend.of(back))
            for (i in 1..8) {
                val off = offHer(s.elbow + (s.wrist - s.elbow).normalized() * ((fore + 1.3f) * i / 8f), back)
                if (off < -0.08f) { bad++; if (bad < 12) report.append("$back side $side $a point $i: %.2f\n".format(off)); break }
            }
        }
        assertEquals("$bad\n$report", 0, bad)
    }

    private fun meshes(m: VulvaAnatomySceneMesh) = listOf(m.blossomBodyMesh, m.blossomPalmsMesh, m.blossomHandsMesh, m.blossomNailsMesh)

    /** Her body, palms, hands and nails as the shader draws them, points and normals. */
    private fun drawnMeshes(s: VulvaDeformationState, scene: VulvaAnatomySceneMesh = VulvaAnatomySceneMesh()): List<FloatArray> {
        scene.update(s, includeLithotomyBody = true)
        val b = LyingBend.of(s); val angle = SitUpBend.angle(s)
        val hole = scene.blossomBodyBindHoleData
        val q = FloatArray(3); val n = FloatArray(3)
        return meshes(scene).mapIndexed { k, m ->
            val out = FloatArray(6 * m.vertexCount)
            for (i in 0 until m.vertexCount) {
                for (c in 0..2) { q[c] = m.vertexBuffer.get(i * st + c); n[c] = m.vertexBuffer.get(i * st + 3 + c) }
                if (b != null) {
                    val mode = if (k == 0) LyingBend.MODE_BODY else LyingBend.MODE_CHEST
                    val rx = if (k == 0) hole[4 * i] * BlossomSdfBodyBuilder.PATCH_RX else 0f
                    val ry = if (k == 0) hole[4 * i + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y else 0f
                    if (k == 0) b.neck?.draw(q[0], q[1], q[2], rx, q)
                    b.drawNormal(q[0], q[1], q[2], mode, rx, ry, n[0], n[1], n[2], n)
                    b.draw(q[0], q[1], q[2], mode, rx, ry, q)
                }
                val turn = SitUpBend.turnAt(q[1], angle)
                val c = kotlin.math.cos(turn); val sn = kotlin.math.sin(turn)
                val ny = c * n[1] - sn * n[2]; val nz = sn * n[1] + c * n[2]
                SitUpBend.bend(q[0], q[1], q[2], angle, q)
                q.copyInto(out, 6 * i); out[6 * i + 3] = n[0]; out[6 * i + 4] = ny; out[6 * i + 5] = nz
            }
            out
        }
    }

    private fun farthest(a: List<FloatArray>, b: List<FloatArray>): Float {
        var most = 0f
        for (m in a.indices) for (i in a[m].indices) most = max(most, abs(a[m][i] - b[m][i]))
        return most
    }

    /** Her hands are drawn as they are solved, whole and with their shading, sitting up too. */
    @Test
    fun herHandsAreDrawnWhereTheyAreSolved() {
        val arm = BackArm(FreeArm(80f, 30f, 70f, 20f))
        fun s(back: LyingBack?, sitUp: Float) = APP_DEFAULTS.copy(leftBackArm = arm, rightBackArm = arm, lyingBack = back, sitUp = sitUp)
        val straight = drawnMeshes(s(null, 0f))
        for (back in few) for (sitUp in sitUps) {
            val now = drawnMeshes(s(back, sitUp))
            // Held free of the bed and of her the arm is the same in her chest's frame.
            for (m in 1..2) for (i in 0 until straight[m].size / 6 step 7) {
                val p = drawn(BlossomArmIkRig.Vec3(straight[m][6 * i], straight[m][6 * i + 1], straight[m][6 * i + 2]), back, sitUp)
                val was = floatArrayOf(straight[m][6 * i + 3], straight[m][6 * i + 4], straight[m][6 * i + 5])
                val tip = drawn(BlossomArmIkRig.Vec3(straight[m][6 * i] + was[0], straight[m][6 * i + 1] + was[1], straight[m][6 * i + 2] + was[2]), back, sitUp) - p
                assertEquals("$back $sitUp", 0f, abs(now[m][6 * i] - p.x) + abs(now[m][6 * i + 1] - p.y) + abs(now[m][6 * i + 2] - p.z), 3e-3f)
                assertEquals("$back $sitUp shading", 0f, abs(now[m][6 * i + 3] - tip.x) + abs(now[m][6 * i + 4] - tip.y) + abs(now[m][6 * i + 5] - tip.z), 6e-3f)
            }
        }
    }

    /** Drawn, her hands lie on the bed and not in it, and her skin holds together from her shoulders to her wrists. */
    @Test
    fun drawnNothingSinksInOrTears() {
        val scene = VulvaAnatomySceneMesh()
        val report = StringBuilder(); var ok = true
        for (pose in listOf(BlossomArmPose.REST, BlossomArmPose.UPPER_CHEST_REST)) {
            val was = drawnMeshes(state(pose), scene)
            val body = scene.blossomBodyMesh
            val tris = IntArray(body.indexCount) { k -> if (body.usesIntIndices) body.intIndexBuffer!!.get(k) else body.indexBuffer.get(k).toInt() and 0xFFFF }
            for (back in few) for (sitUp in sitUps) {
                val now = drawnMeshes(state(pose, sitUp, back), scene)
                val q = FloatArray(3); var low = 0f
                for (m in 1..2) for (i in 0 until now[m].size / 6) {
                    SitUpBend.unbend(now[m][6 * i], now[m][6 * i + 1], now[m][6 * i + 2], SitUpBend.ANGLE * sitUp, q)
                    low = max(low, BlossomBodyBuilder.mattressSurfaceZ(q[1]) - q[2])
                }
                var tear = 0f
                fun edge(a: FloatArray, i: Int, j: Int) = sqrt(sq(a[6 * i] - a[6 * j]) + sq(a[6 * i + 1] - a[6 * j + 1]) + sq(a[6 * i + 2] - a[6 * j + 2]))
                for (t in tris.indices step 3) for (e in 0..2) {
                    val i = tris[t + e]; val j = tris[t + (e + 1) % 3]
                    tear = max(tear, edge(now[0], i, j) - 1.6f * edge(was[0], i, j))
                }
                report.append("$pose $back sitting up $sitUp: %.3f into the bed, a gap of %.3f\n".format(low, tear))
                if (low > 0.06f || tear > 0.12f) ok = false
            }
        }
        assertTrue(report.toString(), ok)
    }

    /** Her toenails, which are drawn with her fingernails, stay on her toes. */
    @Test
    fun herToenailsStayOnHerToes() {
        val was = drawnMeshes(state(BlossomArmPose.REST))[3]
        for (back in few) for (sitUp in sitUps) {
            val now = drawnMeshes(state(BlossomArmPose.REST, sitUp, back))[3]
            var n = 0
            for (i in 0 until was.size / 6) if (was[6 * i + 1] < -3f) {
                n++
                for (c in 0..5) assertEquals("$back", was[6 * i + c], now[6 * i + c], 2e-3f)
            }
            assertTrue("toenails: $n", n > 100)
        }
    }

    /** One scene kept from frame to frame, as in the app: each change is drawn, and straightening up brings her back exactly. */
    @Test
    fun aKeptSceneFollowsEachChange() {
        val scene = VulvaAnatomySceneMesh()
        val s = state(BlossomArmPose.REST)
        val rest = drawnMeshes(s, scene)
        var last = rest
        for (n in listOf(s.copy(lyingBack = LyingBack(10f, 0f, 0f)), s.copy(lyingBack = LyingBack(10f, 12f, 0f)), s.copy(lyingBack = LyingBack(10f, 12f, 0f), sitUp = 0.6f),
            s.copy(lyingBack = LyingBack(-20f, 12f, 10f), leftLegSpread = 0.8f))) {
            val now = drawnMeshes(n, scene)
            assertTrue("$n not drawn", farthest(now, last) > 0.05f)
            assertTrue("left something behind: ${farthest(now, drawnMeshes(n))}", farthest(now, drawnMeshes(n)) < 1e-4f)
            last = now
        }
        assertTrue("back as she lay: ${farthest(drawnMeshes(s, scene), rest)}", farthest(drawnMeshes(s, scene), rest) < 1e-5f)
    }

    /** A degree of any slider moves her arms a little, never a jump. */
    @Test
    fun aDegreeMovesHerArmsALittle() {
        val arms = listOf<BackArm?>(null, BackArm(FreeArm(0f, 85f, 0f)), BackArm(FreeArm(60f, 20f, 90f, 80f)))
        var most = 0f; var where = ""
        for (pose in BlossomArmPose.entries) for (arm in if (pose == BlossomArmPose.REST) arms else listOf(null)) for (side in sides) for (sitUp in sitUps) for (axis in 0..2) for (other in listOf(0f, 12f)) {
            fun at(d: Float): List<BlossomArmIkRig.Vec3> {
                val back = when (axis) { 0 -> LyingBack(d, other, 0f); 1 -> LyingBack(0f, d, other); else -> LyingBack(other, 0f, d) }
                val a = BlossomArmIkRig.liveBackArm(side, state(pose, sitUp, back).withBackArm(side, arm))
                return listOf(a.elbow, a.wrist, a.wrist + a.poseHand.axisY).map { drawn(it, back, sitUp) }
            }
            var was: List<BlossomArmIkRig.Vec3>? = null
            for (d in (if (axis == 0) -30 else -20)..20) {
                val now = at(d.toFloat())
                was?.forEachIndexed { i, p -> val m = (now[i] - p).len(); if (m > most) { most = m; where = "$pose $arm side $side sitting up $sitUp axis $axis at $d (other $other) point $i" } }
                was = now
            }
        }
        assertTrue("$most: $where", most < 0.3f)
    }
}
