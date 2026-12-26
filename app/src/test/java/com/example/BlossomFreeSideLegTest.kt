package com.example

import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.PoseHandle
import com.example.ui.components.PoseHandles
import com.example.ui.components.PosePart
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import com.example.ui.components.withHip
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** Lying on her side the ground stops her lower leg from opening downward: it rests there and never flips over. */
class BlossomFreeSideLegTest {
    private val low = -1f
    private val state: VulvaDeformationState by lazy {
        val s = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true,
            freeLegPose = FreePosition.ON_SIDE.start())
        VulvaAnatomySceneMesh().update(s, includeLithotomyBody = true)
        PoseHandles.grounded(s, null)
    }

    private fun posed(hip: Float, out: Float, knee: Float, arch: Float = 0f) =
        state.copy(freeLegPose = state.freeLegPose.copy(archDeg = arch).withHip(low, hip).withOutward(low, out).withKnee(low, knee))

    private fun at(part: PosePart, s: VulvaDeformationState) = PoseHandles.point(PoseHandle(part, low), s)

    private fun apart(a: FloatArray, b: FloatArray): Float {
        val x = a[0] - b[0]; val y = a[1] - b[1]; val z = a[2] - b[2]
        return sqrt(x * x + y * y + z * z)
    }

    @Test
    fun aDegreeOfAnyJointMovesItsFootAboutADegreesWay() {
        var worst = 0f
        var where = ""
        for (hip in 12..89 step 7) for (out in 2..44 step 3) for (knee in 0..88 step 8) for (arch in listOf(0f, 15f)) {
            val p = at(PosePart.FOOT, posed(hip.toFloat(), out.toFloat(), knee.toFloat(), arch))
            for (n in listOf(posed(hip + 1f, out.toFloat(), knee.toFloat(), arch), posed(hip.toFloat(), out + 1f, knee.toFloat(), arch),
                posed(hip.toFloat(), out.toFloat(), knee + 1f, arch))) {
                val d = apart(p, at(PosePart.FOOT, n))
                if (d > worst) { worst = d; where = "hip $hip out $out knee $knee arch $arch" }
            }
        }
        assertTrue("%.2f at $where".format(worst), worst < 0.25f)
    }

    @Test
    fun turnedOutItStaysOnTheGroundAndKeepsItsHipAndKneeBend() {
        val rest = at(PosePart.KNEE, posed(45f, 2f, 60f))
        val turned = at(PosePart.KNEE, posed(45f, 45f, 60f))
        assertTrue("hip's bend kept: ${rest.toList()} ${turned.toList()}", apart(rest, turned) < 0.8f)
        for (hip in listOf(12f, 45f, 90f)) for (out in listOf(2f, 20f, 45f)) for (knee in listOf(0f, 60f, 90f)) {
            val pose = posed(hip, out, knee)
            val free = FreeLegPose.of(pose)!!
            val p = at(PosePart.KNEE, pose)
            assertTrue("knee under the ground at $hip $out $knee", free.position.groundAt(free.groundHeight).clear(p[0], p[1], p[2]) > 0.3f)
        }
    }
}
