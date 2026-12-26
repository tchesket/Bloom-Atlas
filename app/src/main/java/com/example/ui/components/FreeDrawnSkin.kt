package com.example.ui.components

/**
 * Her body's skin as a free pose draws it ([FreeSupport.drawnBody]), kept from one posing to the next. Finding her
 * ground poses her several times over ([VulvaAnatomySceneMesh.update]) and each time asks where her skin is drawn; most
 * of it has not moved. A point is worked out again only from the step on whose input changed: the free pose's mix
 * ([PelvisJoint.freePose]) of where it was uploaded, her neck's bend, her back's. The result is bit for bit the same.
 */
internal class FreeDrawnSkin(private val body: DynamicGlMesh, private val support: FreeSupport) {
    /** Where each vertex is drawn, x, y, z, as of the last [refresh] or [redraw]. */
    val points = FloatArray(3 * body.vertexCount)

    /** How many vertices [refresh] has worked out so far, in all: what a slider step costs, on any machine. */
    var workedOut = 0L
        private set

    // Per vertex x, y, z: as uploaded, after the free pose's mix, after her neck.
    private val uploaded = FloatArray(points.size) { Float.NaN }
    private val mixed = FloatArray(points.size)
    private val necked = FloatArray(points.size)

    // What the points were worked out for.
    private var blend = Float.NaN
    private var neck: FreeNeck? = null
    private var back: FreeBack? = null

    /** Brings [points] up to date with the uploaded skin and [free]; how many vertices had to be worked out again. */
    fun refresh(free: FreeLegPose): Int {
        val u = free.blend
        val newNeck = free.neck
        val newBack = free.back
        val mixAll = u != blend
        val neckAll = !FreeNeck.sameBend(newNeck, neck)
        val backAll = !FreeBack.sameBend(newBack, back)
        blend = u; neck = newNeck; back = newBack
        val counts = IntArray(BlossomParallelWorkers.parallelism)
        BlossomParallelWorkers.parallelFor(body.vertexCount, minChunk = 512) { worker, start, end ->
            var n = 0
            val q = FloatArray(3)
            for (v in start until end) if (point(v, mixAll, neckAll, backAll, q)) n++
            counts[worker] += n
        }
        return counts.sum().also { workedOut += it }
    }

    /** Vertex [v] was moved in the uploaded skin since the last [refresh]: its point brought up to date. */
    fun redraw(v: Int, scratch: FloatArray) { point(v, false, false, false, scratch) }

    /** Brings vertex [v] up to date; whether any of it had to be worked out. */
    private fun point(v: Int, mixAll: Boolean, neckAll: Boolean, backAll: Boolean, q: FloatArray): Boolean {
        val o = 3 * v
        val s = v * DynamicGlMesh.FLOATS_PER_VERTEX
        val b = body.vertexBuffer
        val x = b.get(s); val y = b.get(s + 1); val z = b.get(s + 2)
        var moved = mixAll || x != uploaded[o] || y != uploaded[o + 1] || z != uploaded[o + 2]
        if (moved) {
            uploaded[o] = x; uploaded[o + 1] = y; uploaded[o + 2] = z
            PelvisJoint.freePose(x, y, z, support.restX(v), support.restY(v), support.restZ(v), blend).copyInto(mixed, o)
        }
        if (moved || neckAll) {
            q[0] = mixed[o]; q[1] = mixed[o + 1]; q[2] = mixed[o + 2]
            neck?.draw(q[0], q[1], q[2], support.restX(v), q)
            // A new neck bend leaves all but her neck and head where they were.
            if (moved || q[0] != necked[o] || q[1] != necked[o + 1] || q[2] != necked[o + 2]) {
                moved = true
                q.copyInto(necked, o)
            }
        }
        if (moved || backAll) {
            val d = back
            if (d != null) d.draw(necked[o], necked[o + 1], necked[o + 2], FreeBack.MODE_BODY, support.restX(v), support.restY(v), q)
            else { q[0] = necked[o]; q[1] = necked[o + 1]; q[2] = necked[o + 2] }
            q.copyInto(points, o)
            moved = true
        }
        return moved
    }
}
