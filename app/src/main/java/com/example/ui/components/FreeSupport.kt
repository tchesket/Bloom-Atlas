package com.example.ui.components

import kotlin.math.abs

/**
 * The skin that carries her in a free pose's position ([FreePosition.support]), as drawn: her body through the
 * free pose's mix and lower back as the vertex shader draws it ([PelvisJoint.freePose], [FreeBack.draw]), her toes
 * through the back's tip. [lowest] is how far the lowest of it is above the ground, which the builder brings to 0.
 *
 * Which skin is which comes from her rest shape and leg skin weights: below the knee (shin and foot weight, with the
 * toes), the thighs (leg skin outside that), the trunk (the rest of her body but her arms ([PelvisJoint.isArm])), and
 * the seat (the trunk below her waist).
 */
internal class FreeSupport(
    private val body: DynamicGlMesh,
    private val bind: FloatArray,
    private val skin: BlossomSdfBodyBuilder.LegSkinCache,
    private val toes: DynamicGlMesh,
    /** Her hands, palms and nails: drawn with the back's tip only. */
    private val tipMeshes: List<DynamicGlMesh> = emptyList(),
) {
    /** Per body vertex: [BELOW_KNEE], [THIGH], [TRUNK], [SEAT] (arms none). */
    val parts: ByteArray by lazy {
        val n = body.vertexCount
        val out = ByteArray(n)
        val leg = FloatArray(n)
        val low = FloatArray(n)
        for (k in skin.bodyVertIndices.indices) {
            val v = skin.bodyVertIndices[k]
            if (v !in 0 until n) continue
            leg[v] = skin.bodyWeights[k]
            low[v] = skin.bodyIkShinW[k] + skin.bodyIkFootW[k]
        }
        for (v in 0 until n) {
            val x = restX(v); val y = restY(v)
            out[v] = when {
                PelvisJoint.isArm(x, y) -> 0
                low[v] >= 0.3f -> BELOW_KNEE
                leg[v] >= 0.5f -> THIGH
                y < SEAT_Y -> (TRUNK.toInt() or SEAT.toInt()).toByte()
                else -> TRUNK
            }
        }
        out
    }

    fun restX(v: Int) = bind[4 * v] * BlossomSdfBodyBuilder.PATCH_RX
    fun restY(v: Int) = bind[4 * v + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
    fun restZ(v: Int) = bind[4 * v + 2]

    /** The body's parts that carry her in [support] (a mask of [parts]). */
    fun mask(support: FreePosition.Support): Int = when (support) {
        FreePosition.Support.KNEES_SHINS_FEET, FreePosition.Support.FEET -> BELOW_KNEE.toInt()
        FreePosition.Support.SEAT_AND_THIGHS -> THIGH.toInt() or SEAT.toInt()
        FreePosition.Support.TRUNK -> TRUNK.toInt()
        FreePosition.Support.TABLE -> 0
    }

    /** Body vertex [v] as drawn for [free], into [out]. */
    fun drawnBody(free: FreeLegPose, v: Int, out: FloatArray) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val b = body.vertexBuffer
        val p = PelvisJoint.freePose(b.get(v * st), b.get(v * st + 1), b.get(v * st + 2), restX(v), restY(v), restZ(v), free.blend)
        free.neck?.draw(p[0], p[1], p[2], restX(v), p)
        val back = free.back
        if (back != null) back.draw(p[0], p[1], p[2], FreeBack.MODE_BODY, restX(v), restY(v), out) else p.copyInto(out)
    }

    /** Her body's skin as drawn, kept between posings: what [drawnBody] gives, worked out only where it moved. */
    val drawn = FreeDrawnSkin(body, this)

    /** Toes vertex [v] as drawn for [free], into [out]. */
    fun drawnToe(free: FreeLegPose, v: Int, out: FloatArray) {
        val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val b = toes.vertexBuffer
        val x = b.get(v * st); val y = b.get(v * st + 1); val z = b.get(v * st + 2)
        val back = free.back
        if (back != null) back.draw(x, y, z, FreeBack.MODE_DRAWN, x, y, out) else { out[0] = x; out[1] = y; out[2] = z }
    }

    /** Her skin that may rest on the ground (all but her arms, with her toes), as drawn for [free]: x, y, z per point. */
    fun drawnSkin(free: FreeLegPose): FloatArray {
        val parts = parts
        drawn.refresh(free)
        val out = FloatArray(3 * (parts.count { it.toInt() != 0 } + toes.vertexCount))
        var o = 0
        for (v in 0 until body.vertexCount) {
            if (parts[v].toInt() == 0) continue
            drawn.points.copyInto(out, o, 3 * v, 3 * v + 3); o += 3
        }
        val q = FloatArray(3)
        for (v in 0 until toes.vertexCount) { drawnToe(free, v, q); q.copyInto(out, o); o += 3 }
        return out
    }

    /**
     * How far the lowest skin of what carries her is above [free]'s ground (its height as it is). Kneeling and
     * standing only the legs that carry her count ([FreeLegPose.carries]).
     */
    fun lowest(free: FreeLegPose): Float {
        val g = free.ground
        val m = mask(free.position.support)
        if (m == 0) return 0f
        val q = FloatArray(3)
        var lo = Float.MAX_VALUE
        val parts = parts
        val balanced = free.position.balanced
        val p = drawn.points
        drawn.refresh(free)
        for (v in 0 until body.vertexCount) {
            if (parts[v].toInt() and m == 0) continue
            if (balanced && !free.carries(if (restX(v) < 0f) -1f else 1f)) continue
            val c = g.clear(p[3 * v], p[3 * v + 1], p[3 * v + 2])
            if (c < lo) lo = c
        }
        if (free.position.support == FreePosition.Support.TRUNK) {
            // Her shoulders as balls of SHOULDER_BALL around each joint: arm skin is not counted, but a shoulder still
            // rests on the ground (on her side the lower one would sink through it).
            val back = free.back
            for (side in floatArrayOf(-1f, 1f)) {
                val sh = FreeBalance.trunkPoint(free, back, side * BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y,
                    BlossomArmIkRig.SHOULDER_Z)
                val c = g.clear(sh.x, sh.y, sh.z) - SHOULDER_BALL
                if (c < lo) lo = c
            }
        }
        if (balanced) {
            val st = DynamicGlMesh.FLOATS_PER_VERTEX
            for (v in 0 until toes.vertexCount) {
                if (!free.carries(if (toes.vertexBuffer.get(v * st) < 0f) -1f else 1f)) continue
                drawnToe(free, v, q)
                val c = g.clear(q[0], q[1], q[2])
                if (c < lo) lo = c
            }
        }
        return lo
    }

    /**
     * Off all fours: skin drawn below [free]'s ground is pushed up to it, along the ground's up, as drawn. The ground
     * rules of her leg rig act on her skin before the vertex shader's free pose mix, which on all fours hardly moves
     * what rests on the table but elsewhere can carry skin through the ground (a heel 0.08 when she sits). Skin at
     * the ground stays where it is, so what carries her still touches it ([lowest]).
     */
    /**
     * The largest push [keepAbove] gave any point of what is drawn, in the current posing: per mesh, the largest push
     * since the mesh was last committed (a commit replaces what [keepAbove] pushed: her nails between its two calls).
     */
    val largestPush get() = pushes.values.maxOrNull() ?: 0f
    private val pushes = HashMap<DynamicGlMesh, Float>()

    /** Starts a posing's count of [largestPush] (the builder, each time it poses her). */
    fun startPosing() = pushes.clear()

    /** [mesh] was committed again: what [keepAbove] pushed in it before is no longer drawn. */
    fun recommitted(mesh: DynamicGlMesh) { pushes.remove(mesh) }

    fun keepAbove(free: FreeLegPose) {
        if (free.position == FreePosition.ALL_FOURS) return
        val g = free.ground
        val q = FloatArray(3)
        val back = free.back
        // Each drawn point is close to rigid in its upload here: push along up, then once more by how far it got.
        fun push(mesh: DynamicGlMesh, draw: (Int, FloatArray) -> Unit) {
            val st = DynamicGlMesh.FLOATS_PER_VERTEX
            val b = mesh.vertexBuffer
            var largest = 0f
            for (v in 0 until mesh.vertexCount) {
                draw(v, q)
                var c = g.clear(q[0], q[1], q[2])
                if (c >= 0f) continue
                var amount = -c
                var total = 0f
                for (step in 0..1) {
                    total += amount
                    val o = v * st
                    b.put(o, b.get(o) + g.upX * amount); b.put(o + 1, b.get(o + 1) + g.upY * amount); b.put(o + 2, b.get(o + 2) + g.upZ * amount)
                    val before = c
                    draw(v, q)
                    c = g.clear(q[0], q[1], q[2])
                    if (c >= -1e-5f) break
                    val slope = (c - before) / amount
                    amount = if (slope > 0.2f) -c / slope else -c
                }
                if (total > largest) largest = total
            }
            pushes[mesh] = maxOf(pushes[mesh] ?: 0f, largest)
        }
        // Her body's skin from what is kept of it: a point is worked out again only once it was pushed (then the push
        // has moved it from what is kept; before, redrawing it finds nothing to do).
        drawn.refresh(free)
        val scratch = FloatArray(3)
        push(body) { v, out -> drawn.redraw(v, scratch); drawn.points.copyInto(out, 0, 3 * v, 3 * v + 3) }
        push(toes) { v, out -> drawnToe(free, v, out) }
        // Her hands and nails turn only with the back's tip ([FreeBack.MODE_TIP]).
        for (mesh in tipMeshes) push(mesh) { v, out ->
            val st = DynamicGlMesh.FLOATS_PER_VERTEX
            val b = mesh.vertexBuffer
            val x = b.get(v * st); val y = b.get(v * st + 1); val z = b.get(v * st + 2)
            if (back != null) back.draw(x, y, z, FreeBack.MODE_TIP, x, y, out) else { out[0] = x; out[1] = y; out[2] = z }
        }
    }

    companion object {
        const val BELOW_KNEE: Byte = 1
        const val THIGH: Byte = 2
        const val TRUNK: Byte = 4
        const val SEAT: Byte = 8
        /** Each shoulder, for the ground's height, as a ball of this radius around its joint (5.6's balance test). */
        const val SHOULDER_BALL = 0.55f
        /** Her waist in her rest shape: the trunk below it is her seat. */
        const val SEAT_Y = 0.8f
        /** How close to the ground the lowest skin is brought before the builder stops (one more pass at most). */
        const val SETTLED = 0.002f

        fun settled(clear: Float) = abs(clear) <= SETTLED
    }
}
