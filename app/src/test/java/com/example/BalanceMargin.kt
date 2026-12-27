package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.FreeBalance
import com.example.ui.components.FreeLegPose
import com.example.ui.components.VulvaAnatomySceneMesh
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 5.6's balance test for a free pose off all fours: contact is skin within [contact] (0.12) of the ground (trunk, seat,
 * thighs, lower legs and feet as drawn, the head as an ellipsoid at (0, 6.55, -0.75) with radii .75/1.05/.95, and a
 * ball of radius .55 at each shoulder; not the arms or hands); the margin is how far inside the contacts' hull, on the
 * ground, her centre of mass ([FreeBalance.centreOfMass], arms hanging) lies (negative outside). Also the lowest skin.
 */
internal object BalanceMargin {
    /** [margin, lowest skin above the ground, contact count]. */
    fun margin(sc: VulvaAnatomySceneMesh, f: FreeLegPose, contact: Float = 0.12f): FloatArray {
        val g = f.ground; val sup = sc.freeSupport; val q = FloatArray(3)
        val pts = ArrayList<FloatArray>()
        fun add(x: Float, y: Float, z: Float) { if (g.clear(x, y, z) <= contact) pts.add(floatArrayOf(g.sideX*x+g.sideY*y+g.sideZ*z, g.fwdX*x+g.fwdY*y+g.fwdZ*z)) }
        var lowest = Float.MAX_VALUE
        val parts = sup.parts
        for (v in 0 until sc.blossomBodyMesh.vertexCount) { if (parts[v].toInt() == 0) continue; sup.drawnBody(f, v, q); add(q[0], q[1], q[2]); lowest = min(lowest, g.clear(q[0], q[1], q[2])) }
        for (v in 0 until sc.blossomToesMesh.vertexCount) { sup.drawnToe(f, v, q); add(q[0], q[1], q[2]) }
        val back = f.back
        // head ellipsoid and shoulder balls
        val c = FreeBalance.trunkPoint(f, back, 0f, 6.55f, -0.75f)
        val ex = FreeBalance.trunkPoint(f, back, 0.01f, 6.55f, -0.75f) - c; val ey = FreeBalance.trunkPoint(f, back, 0f, 6.56f, -0.75f) - c; val ez = FreeBalance.trunkPoint(f, back, 0f, 6.55f, -0.74f) - c
        val axes = listOf(ex.normalized() * 0.75f, ey.normalized() * 1.05f, ez.normalized() * 0.95f)
        val u = BlossomArmIkRig.Vec3(g.upX, g.upY, g.upZ)
        var sx = 0f; var sy = 0f; var sz = 0f; var n2 = 0f
        for (a in axes) { val d = a.dot(u); sx += a.x * d; sy += a.y * d; sz += a.z * d; n2 += d * d }
        val n = sqrt(n2); add(c.x - sx / n, c.y - sy / n, c.z - sz / n)
        for (side in floatArrayOf(-1f, 1f)) { val s = FreeBalance.trunkPoint(f, back, side * BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y, BlossomArmIkRig.SHOULDER_Z)
            add(s.x - 0.55f * g.upX, s.y - 0.55f * g.upY, s.z - 0.55f * g.upZ) }
        val b = f.balance
        val legs = FreeBalance.legs(f, f.balance?.kneeDeg ?: Float.NaN, { side -> b?.foot(side)?.takeIf { !it.isNaN() } ?: 0f })
        val com = FreeBalance.centreOfMass(f, legs)
        val cp = floatArrayOf(g.sideX*com.x+g.sideY*com.y+g.sideZ*com.z, g.fwdX*com.x+g.fwdY*com.y+g.fwdZ*com.z)
        // hull
        val ps = pts.sortedWith(compareBy({ it[0] }, { it[1] }))
        fun cr(o: FloatArray, a: FloatArray, b2: FloatArray) = (a[0]-o[0])*(b2[1]-o[1]) - (a[1]-o[1])*(b2[0]-o[0])
        val h = ArrayList<FloatArray>()
        for (p in ps) { while (h.size >= 2 && cr(h[h.size-2], h[h.size-1], p) <= 0f) h.removeAt(h.size-1); h.add(p) }
        val lo = h.size + 1
        for (p in ps.asReversed()) { while (h.size >= lo && cr(h[h.size-2], h[h.size-1], p) <= 0f) h.removeAt(h.size-1); h.add(p) }
        h.removeAt(h.size-1)
        var m = Float.MAX_VALUE; var inside = true
        for (i in h.indices) { val a = h[i]; val bb = h[(i+1) % h.size]
            val ex2 = bb[0]-a[0]; val ey2 = bb[1]-a[1]; val l = sqrt(ex2*ex2+ey2*ey2).coerceAtLeast(1e-9f)
            val d = (ex2*(cp[1]-a[1]) - ey2*(cp[0]-a[0])) / l
            if (d < 0f) inside = false; m = min(m, abs(d)) }
        return floatArrayOf(if (inside) m else -m, lowest, pts.size.toFloat())
    }
}
