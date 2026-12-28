package com.example.ui.components

/**
 * A leg raised off the bed as she lies on her back ([VulvaDeformationState.leftLegRaise], Alpha Lab "Free movement"). The
 * leg is solved as it lies on the bed, straight or bent, apart or fallen out, and then turned up about its hip as one
 * piece ([BlossomLegIkRig]): a straight leg goes up toward the ceiling, a bent one brings its knee toward her chest. Her
 * pelvis stays where it is.
 */
internal object LegRaise {
    /** As far as a leg is raised (degrees): a straight one is then about straight up, a bent one's thigh some 30 past it. */
    const val MAX = 90f

    /** How far [side]'s leg (-1 or +1 along x) is raised in [s], degrees; below [NONE] it lies on the bed (0). */
    fun of(s: VulvaDeformationState, side: Float): Float {
        if (s.allFoursMode) return 0f
        val deg = (if (side < 0f) s.leftLegRaise else s.rightLegRaise).coerceIn(0f, MAX)
        return if (deg <= NONE) 0f else deg
    }

    /** Whether either leg is raised in [s]. */
    fun any(s: VulvaDeformationState): Boolean = of(s, -1f) > NONE || of(s, 1f) > NONE

    /** Below this a leg lies on the bed. */
    const val NONE = 1e-3f

    /** What bends her over a raised leg in [s], or null: neither ([RaisedLegs] keeps the leg out of it). */
    fun bentOver(s: VulvaDeformationState): Any? {
        val sit = SitUpBend.angle(s)
        val back = s.lyingBack?.takeIf { !it.straight }
        return if (any(s) && (sit > 0f || back != null)) sit to back else null
    }
}

/**
 * A raised leg reaches over her belly, where what is drawn bends as she sits up ([SitUpBend]) or her lower back is bent
 * ([LyingBend]). It is not carried by her chest: like her arms', its points are written so that the bend draws them where
 * the leg is. This works on what was uploaded, after each commit of a mesh.
 */
internal class RaisedLegs(
    private val body: DynamicGlMesh, private val bind: FloatArray, private val skin: BlossomSdfBodyBuilder.LegSkinCache,
    private val toes: DynamicGlMesh, private val nails: DynamicGlMesh
) {
    private companion object {
        /** Skin resting below this is not moved by her pelvis's joint. */
        const val JOINT_FROM = PelvisJoint.FEET_NONE
    }

    private val p = FloatArray(3)
    private val q = FloatArray(3)
    private val n = FloatArray(3)

    /** Her skin of [s]'s raised legs. */
    fun keepBody(s: VulvaDeformationState) {
        val sit = SitUpBend.angle(s)
        if (sit <= 0f) return
        val b = body.vertexBuffer
        val joint = OnBackTilt.pelvisJoint(s)
        for (k in skin.bodyVertIndices.indices) {
            if (LegRaise.of(s, skin.bodySides[k]) <= LegRaise.NONE) continue
            val v = skin.bodyVertIndices[k]
            val o = v * DynamicGlMesh.FLOATS_PER_VERTEX
            val x = b.get(o); val y = b.get(o + 1); val z = b.get(o + 2)
            val by = bind[4 * v + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            if (y <= SitUpBend.Y0 && by < JOINT_FROM) continue
            val bx = bind[4 * v] * BlossomSdfBodyBuilder.PATCH_RX; val bz = bind[4 * v + 2]
            // Skin bends as far as its place on her does. Her pelvis's joint comes first; her lower back's bend starts above
            // where her legs end ([LyingBend.Y0]).
            val jointed = joint && PelvisJoint.reach(bx, by, bz) > 0f
            val at = if (jointed) PelvisJoint.onBack(x, y, z, bx, by, bz) else floatArrayOf(x, y, z)
            val place = if (jointed) PelvisJoint.onBack(bx, by, bz)[1] else by
            if (at[1] <= SitUpBend.Y0 || at[1] <= place) continue
            SitUpBend.bend(at[0], at[1], at[2], sit, q, place)
            SitUpBend.unbend(q[0], q[1], q[2], sit, p)
            val turned = SitUpBend.turnAt(p[1], sit) - SitUpBend.turnAt(place, sit)
            if (jointed) PelvisJoint.offBack(p, y, z, bx, by, bz)
            for (i in 0..2) b.put(o + i, p[i])
            turnBack(b, o, turned)
        }
    }

    /** Her toes. */
    fun keepToes(s: VulvaDeformationState) = keep(s, toes, 0)

    /** Her toenails, before her lower back places them ([LyingBend.placeToenails]). */
    fun keepToenails(s: VulvaDeformationState) = keep(s, nails, skin.toeNailStartVert)

    private fun keep(s: VulvaDeformationState, mesh: DynamicGlMesh, start: Int) {
        val sit = SitUpBend.angle(s)
        val lying = if (mesh === toes) LyingBend.of(s) else null
        if (sit <= 0f && lying == null) return
        val b = mesh.vertexBuffer
        for (v in start until mesh.vertexCount) {
            val o = v * DynamicGlMesh.FLOATS_PER_VERTEX
            val x = b.get(o); val y = b.get(o + 1); val z = b.get(o + 2)
            if (LegRaise.of(s, x) <= LegRaise.NONE || y <= SitUpBend.Y0) continue
            SitUpBend.unbend(x, y, z, sit, p)
            turnBack(b, o, SitUpBend.turnAt(p[1], sit))
            lying?.let {
                for (i in 0..2) n[i] = b.get(o + 3 + i)
                it.unbend(p[0], p[1], p[2], p)
                it.sliceTurnBack(p[1], n)
                for (i in 0..2) b.put(o + 3 + i, n[i])
            }
            for (i in 0..2) b.put(o + i, p[i])
        }
    }

    /** The normal at [o] turned back by [a], as the bend will not turn it: she is shaded as she lies. */
    private fun turnBack(b: java.nio.FloatBuffer, o: Int, a: Float) {
        val c = kotlin.math.cos(a); val sn = kotlin.math.sin(a)
        val ny = b.get(o + 4); val nz = b.get(o + 5)
        b.put(o + 4, c * ny + sn * nz); b.put(o + 5, c * nz - sn * ny)
    }
}
