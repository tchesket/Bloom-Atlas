package com.example.ui.components

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Beta Heads "MakeHuman (new)": the CC0 MakeHuman head built offline by `tools/makehuman/build_assets.py`
 * into `assets/heads/makehuman/`. Positions are MakeHuman units until fitted onto Blossom's eyes.
 */
internal class MakeHumanMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    val indices: IntArray
) {
    val vertexCount: Int get() = positions.size / 3
}

/** Eyeball centres (MakeHuman units) and the skin texture's median linear colour (0..1). */
internal class MakeHumanMeta(val eyeCentreL: FloatArray, val eyeCentreR: FloatArray, val skinMeanRgb: FloatArray)

internal object MakeHumanHeadAssets {
    /** Opens a file under `assets/heads/makehuman/`. Set by MainActivity (and by tests). */
    @Volatile var opener: ((String) -> InputStream)? = null

    private var headCache: MakeHumanMesh? = null
    private var lashesCache: MakeHumanMesh? = null
    private var metaCache: MakeHumanMeta? = null

    @Synchronized fun head(): MakeHumanMesh? = headCache ?: loadMesh("head.bin")?.also { headCache = it }
    @Synchronized fun lashes(): MakeHumanMesh? = lashesCache ?: loadMesh("lashes.bin")?.also { lashesCache = it }
    @Synchronized fun meta(): MakeHumanMeta? =
        metaCache ?: read("meta.txt")?.let { runCatching { parseMeta(String(it, Charsets.UTF_8)) }.getOrNull() }
            ?.also { metaCache = it }

    fun available(): Boolean = head() != null && lashes() != null && meta() != null

    @Synchronized fun resetForTest() { headCache = null; lashesCache = null; metaCache = null }

    private fun read(name: String): ByteArray? {
        val open = opener ?: return null
        return runCatching { open(name).use { it.readBytes() } }.getOrNull()
    }

    private fun loadMesh(name: String): MakeHumanMesh? =
        read(name)?.let { runCatching { parseMesh(it) }.getOrNull() }

    /** Parses the `BAMH` v1 layout written by build_assets.py; throws [IllegalArgumentException] if malformed. */
    internal fun parseMesh(bytes: ByteArray): MakeHumanMesh {
        require(bytes.size >= 16) { "mesh too short" }
        require(bytes[0] == 'B'.code.toByte() && bytes[1] == 'A'.code.toByte() &&
            bytes[2] == 'M'.code.toByte() && bytes[3] == 'H'.code.toByte()) { "bad magic" }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(4)
        require(bb.int == 1) { "unsupported version" }
        val v = bb.int; val n = bb.int
        require(v > 0 && n > 0 && n % 3 == 0) { "bad counts" }
        require(bytes.size.toLong() == 16L + v * 32L + n * 4L) { "size mismatch" }
        val pos = FloatArray(v * 3) { bb.float }
        val nrm = FloatArray(v * 3) { bb.float }
        val uv = FloatArray(v * 2) { bb.float }
        val idx = IntArray(n) { bb.int }
        require(idx.all { it in 0 until v }) { "index out of range" }
        return MakeHumanMesh(pos, nrm, uv, idx)
    }

    internal fun parseMeta(text: String): MakeHumanMeta {
        val kv = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .associate { line -> line.split(Regex("\\s+")).let { p -> p[0] to FloatArray(p.size - 1) { p[it + 1].toFloat() } } }
        fun v3(k: String) = requireNotNull(kv[k]) { "missing $k" }.also { require(it.size == 3) { "bad $k" } }
        return MakeHumanMeta(v3("eyeCentreL"), v3("eyeCentreR"), v3("skinMeanRgb"))
    }
}

/** Algebraic least-squares sphere fit (`x²+y²+z² = 2ax + 2by + 2cz + d`); returns the centre (a, b, c). */
internal fun sphereFitCentre(xyz: FloatArray): FloatArray {
    val n = xyz.size / 3
    // Normal equations A^T A x = A^T b with rows [2x, 2y, 2z, 1]; centred on the mean for conditioning.
    var mx = 0.0; var my = 0.0; var mz = 0.0
    for (i in 0 until n) { mx += xyz[i * 3]; my += xyz[i * 3 + 1]; mz += xyz[i * 3 + 2] }
    mx /= n; my /= n; mz /= n
    val ata = Array(4) { DoubleArray(4) }; val atb = DoubleArray(4)
    for (i in 0 until n) {
        val x = xyz[i * 3] - mx; val y = xyz[i * 3 + 1] - my; val z = xyz[i * 3 + 2] - mz
        val row = doubleArrayOf(2 * x, 2 * y, 2 * z, 1.0); val b = x * x + y * y + z * z
        for (r in 0 until 4) { atb[r] += row[r] * b; for (c in 0 until 4) ata[r][c] += row[r] * row[c] }
    }
    val sol = solve4(ata, atb)
    return floatArrayOf((sol[0] + mx).toFloat(), (sol[1] + my).toFloat(), (sol[2] + mz).toFloat())
}

private fun solve4(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
    val m = Array(4) { r -> DoubleArray(5) { c -> if (c < 4) a[r][c] else b[r] } }
    for (col in 0 until 4) {
        val piv = (col until 4).maxByOrNull { kotlin.math.abs(m[it][col]) }!!
        val t = m[col]; m[col] = m[piv]; m[piv] = t
        for (r in 0 until 4) if (r != col) {
            val f = m[r][col] / m[col][col]
            for (c in col until 5) m[r][c] -= f * m[col][c]
        }
    }
    return DoubleArray(4) { m[it][4] / m[it][it] }
}

/** Uniform scale plus translation taking MakeHuman model space to world space (no rotation). */
internal class SimilarityFit(val scale: Float, val tx: Float, val ty: Float, val tz: Float)

/** Scale = ratio of inter-eye distances; translation maps the eye midpoints together. */
internal fun fitMakeHumanToEyes(meta: MakeHumanMeta, worldEyeL: FloatArray, worldEyeR: FloatArray): SimilarityFit {
    fun dist(a: FloatArray, b: FloatArray): Float {
        val dx = a[0] - b[0]; val dy = a[1] - b[1]; val dz = a[2] - b[2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
    val s = dist(worldEyeL, worldEyeR) / dist(meta.eyeCentreL, meta.eyeCentreR)
    fun t(k: Int) = 0.5f * (worldEyeL[k] + worldEyeR[k]) - s * 0.5f * (meta.eyeCentreL[k] + meta.eyeCentreR[k])
    return SimilarityFit(s, t(0), t(1), t(2))
}

/** Sphere-fit centres of the +x and -x halves of an eyes mesh (left = +x). */
internal fun eyeSphereCentres(eyes: DynamicGlMesh): Pair<FloatArray, FloatArray> {
    val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    val pos = ArrayList<Float>(); val neg = ArrayList<Float>()
    for (i in 0 until eyes.vertexCount) {
        val b = i * stride
        val dst = if (eyes.vertexData[b] > 0f) pos else neg
        for (k in 0..2) dst.add(eyes.vertexData[b + k])
    }
    return sphereFitCentre(pos.toFloatArray()) to sphereFitCentre(neg.toFloatArray())
}

private fun smooth01(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Angle-sorted closed polyline sampled by angle about (ax, az); values are any per-node float tuples. */
private class AngleRing(angles: FloatArray, private val values: FloatArray, private val width: Int) {
    private val order = angles.indices.sortedBy { angles[it] }.toIntArray()
    private val sorted = FloatArray(order.size) { angles[order[it]] }

    /** Writes the value at angle [theta] into [out]; also returns the (node a, node b, fraction) used. */
    fun sample(theta: Float, out: FloatArray) {
        val n = sorted.size
        var hi = sorted.indexOfFirst { it >= theta }
        val a: Int; val b: Int; val f: Float
        if (hi <= 0) { // wrap segment between last and first
            a = n - 1; b = 0
            val span = sorted[0] + 2f * PI.toFloat() - sorted[n - 1]
            val d = if (theta >= sorted[n - 1]) theta - sorted[n - 1] else theta + 2f * PI.toFloat() - sorted[n - 1]
            f = if (hi == 0 && theta == sorted[0]) 1f else (d / span).coerceIn(0f, 1f)
        } else {
            a = hi - 1; b = hi
            f = ((theta - sorted[a]) / (sorted[b] - sorted[a]).coerceAtLeast(1e-9f)).coerceIn(0f, 1f)
        }
        val ia = order[a] * width; val ib = order[b] * width
        for (k in 0 until width) out[k] = values[ia + k] * (1f - f) + values[ib + k] * f
    }
}

/** Canonical vertex ids after welding coincident positions (UV seams split vertices in the asset). */
private fun weldByPosition(pos: FloatArray): IntArray {
    val ids = HashMap<Triple<Int, Int, Int>, Int>()
    return IntArray(pos.size / 3) { v ->
        val k = Triple(Math.round(pos[v * 3] * 1e5f), Math.round(pos[v * 3 + 1] * 1e5f), Math.round(pos[v * 3 + 2] * 1e5f))
        ids.getOrPut(k) { v }
    }
}

/** Boundary loops (edges used by exactly one triangle) over welded vertex ids, each as an ordered id list. */
private fun boundaryLoops(indices: IntArray, canon: IntArray): List<IntArray> {
    val count = HashMap<Long, Int>()
    fun key(a: Int, b: Int) = if (a < b) (a.toLong() shl 32) or b.toLong() else (b.toLong() shl 32) or a.toLong()
    for (t in 0 until indices.size / 3) for (e in 0..2) {
        val a = canon[indices[t * 3 + e]]; val b = canon[indices[t * 3 + (e + 1) % 3]]
        if (a == b) continue
        val k = key(a, b); count[k] = (count[k] ?: 0) + 1
    }
    val adj = HashMap<Int, MutableList<Int>>()
    for ((k, c) in count) if (c == 1) {
        val a = (k shr 32).toInt(); val b = (k and 0xFFFFFFFFL).toInt()
        adj.getOrPut(a) { ArrayList() }.add(b); adj.getOrPut(b) { ArrayList() }.add(a)
    }
    val seen = HashSet<Int>(); val loops = ArrayList<IntArray>()
    for (start in adj.keys) {
        if (start in seen) continue
        val loop = ArrayList<Int>(); var prev = -1; var cur = start
        while (cur !in seen) {
            seen.add(cur); loop.add(cur)
            val next = adj[cur]!!.firstOrNull { it != prev && it !in seen } ?: break
            prev = cur; cur = next
        }
        loops.add(loop.toIntArray())
    }
    return loops
}

/**
 * Moves the head's bottom boundary loop onto the body neck ring ([ring]: 10 floats per ring vertex) and blends
 * the band above it. Returns the bottom loop's vertex indices. [pos]/[nrm] are 3 floats per vertex, edited in place.
 */
internal fun snapNeckToBodyRing(pos: FloatArray, nrm: FloatArray, indices: IntArray, ring: FloatArray, band: Float = 0.20f): IntArray {
    val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    val rn = ring.size / stride
    var ax = 0f; var az = 0f; var ringMeanY = 0f
    for (i in 0 until rn) { ax += ring[i * stride]; az += ring[i * stride + 2]; ringMeanY += ring[i * stride + 1] }
    ax /= rn; az /= rn; ringMeanY /= rn
    // The neck edge is the outermost of the low loops: MakeHuman's throat tube is cut at the same height inside it.
    val canon = weldByPosition(pos)
    val loops = boundaryLoops(indices, canon)
    fun meanY(l: IntArray) = l.sumOf { pos[it * 3 + 1].toDouble() } / l.size
    fun meanRadius(l: IntArray) = l.sumOf { v ->
        val dx = pos[v * 3] - ax; val dz = pos[v * 3 + 2] - az; sqrt(dx * dx + dz * dz).toDouble()
    } / l.size
    val lowest = loops.minOf { meanY(it) }
    val neckIds = loops.filter { meanY(it) < lowest + band }.maxByOrNull { meanRadius(it) }!!.toHashSet()
    // Every copy of a welded loop vertex is on the loop.
    val loop = (0 until pos.size / 3).filter { canon[it] in neckIds }.toIntArray()
    val ringAngles = FloatArray(rn) { atan2(ring[it * stride] - ax, ring[it * stride + 2] - az) }
    val ringVals = FloatArray(rn * 6) { ring[(it / 6) * stride + it % 6] }
    val ringAt = AngleRing(ringAngles, ringVals, 6)
    fun angle(v: Int) = atan2(pos[v * 3] - ax, pos[v * 3 + 2] - az)

    val tmp = FloatArray(6)
    val loopAngles = FloatArray(loop.size)
    val loopDelta = FloatArray(loop.size * 3)
    for ((j, v) in loop.withIndex()) {
        val th = angle(v); loopAngles[j] = th
        ringAt.sample(th, tmp)
        for (k in 0..2) { loopDelta[j * 3 + k] = tmp[k] - pos[v * 3 + k]; pos[v * 3 + k] = tmp[k] }
        val l = sqrt(tmp[3] * tmp[3] + tmp[4] * tmp[4] + tmp[5] * tmp[5]).coerceAtLeast(1e-9f)
        for (k in 0..2) nrm[v * 3 + k] = tmp[3 + k] / l
    }
    val deltaAt = AngleRing(loopAngles, loopDelta, 3)
    val onLoop = HashSet<Int>(loop.toList())
    val d = FloatArray(3)
    for (v in 0 until pos.size / 3) {
        if (v in onLoop) continue
        val y = pos[v * 3 + 1]
        if (y >= ringMeanY + band) continue
        val w = 1f - smooth01(ringMeanY, ringMeanY + band, y)
        val th = angle(v)
        deltaAt.sample(th, d); ringAt.sample(th, tmp)
        for (k in 0..2) pos[v * 3 + k] += w * d[k]
        var nx = nrm[v * 3] + (tmp[3] - nrm[v * 3]) * w
        var ny = nrm[v * 3 + 1] + (tmp[4] - nrm[v * 3 + 1]) * w
        var nz = nrm[v * 3 + 2] + (tmp[5] - nrm[v * 3 + 2]) * w
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-6f) { nx = tmp[3]; ny = tmp[4]; nz = tmp[5] } else { nx /= l; ny /= l; nz /= l }
        nrm[v * 3] = nx; nrm[v * 3 + 1] = ny; nrm[v * 3 + 2] = nz
    }
    return loop
}

/** The v84 cervical rotation weight (Hermite ramp above the stitch), without v84's SDF head-dominance term. */
internal fun makeHumanCervicalWeight(wy: Float, wz: Float): Float {
    val zAxis = BlossomCraniofacialV84Builder.neckAxisZAt(BlossomCraniofacialV84Builder.NECK_STITCH_Y)
    val antW = smooth01(-0.14f, 0.28f, wz - zAxis)
    val spanY = 0.50f - 0.14f * antW
    val t = ((wy - BlossomCraniofacialV84Builder.NECK_STITCH_Y) / spanY).coerceIn(0f, 1f)
    if (t >= 0.9999f) return 1f
    val t2 = t * t; val t3 = t2 * t
    return (1.15f * (t3 - 2f * t2 + t) + (-2f * t3 + 3f * t2)).coerceIn(0f, 1f)
}

private fun fittedCopy(asset: MakeHumanMesh, fit: SimilarityFit): FloatArray {
    val p = asset.positions.copyOf()
    for (i in 0 until asset.vertexCount) {
        p[i * 3] = p[i * 3] * fit.scale + fit.tx
        p[i * 3 + 1] = p[i * 3 + 1] * fit.scale + fit.ty
        p[i * 3 + 2] = p[i * 3 + 2] * fit.scale + fit.tz
    }
    return p
}

/** UVs as stored for GL: (u, 1 - v), because the assets use OBJ's bottom-up v and bitmaps load top-down. */
private fun glUvs(asset: MakeHumanMesh) = FloatArray(asset.uvs.size) { if (it % 2 == 0) asset.uvs[it] else 1f - asset.uvs[it] }

/** The fitted, neck-stitched MakeHuman head as a static v84-style head result. */
internal fun buildMakeHumanHead(
    asset: MakeHumanMesh,
    @Suppress("UNUSED_PARAMETER") meta: MakeHumanMeta,
    fit: SimilarityFit,
    stitch: BlossomCraniofacialV84Builder.BodyNeckStitchCache
): BlossomCraniofacialV84Builder.HeadV84Result {
    val n = asset.vertexCount
    val pos = fittedCopy(asset, fit)
    val nrm = asset.normals.copyOf()
    val loop = snapNeckToBodyRing(pos, nrm, asset.indices, stitch.orderedLoopPosNormMat)
    val onLoop = BooleanArray(n).also { f -> loop.forEach { f[it] = true } }
    val mesh = DynamicGlMesh(n, asset.indices.size)
    val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    val d = mesh.vertexData
    val tags = IntArray(n)
    val cerv = FloatArray(n)
    for (i in 0 until n) {
        val b = i * stride
        for (k in 0..2) { d[b + k] = pos[i * 3 + k]; d[b + 3 + k] = nrm[i * 3 + k] }
        d[b + 6] = 0f; d[b + 7] = 0.018f; d[b + 8] = 1f; d[b + 9] = 0.008f
        if (onLoop[i]) {
            tags[i] = BlossomCraniofacialV84Builder.TAG_NECK_STITCH
        } else {
            tags[i] = BlossomCraniofacialV84Builder.TAG_GENERAL
            cerv[i] = makeHumanCervicalWeight(pos[i * 3 + 1], pos[i * 3 + 2])
        }
    }
    if (mesh.usesIntIndices) mesh.setIntIndices(asset.indices)
    else mesh.setIndices(ShortArray(asset.indices.size) { asset.indices[it].toShort() })
    mesh.uvData = glUvs(asset)
    mesh.commitVertices()
    return BlossomCraniofacialV84Builder.HeadV84Result(
        mesh = mesh,
        headNeckVertCount = n,
        headNeckTriCount = asset.indices.size / 3,
        vertexTags = tags,
        cervicalRotWeights = cerv,
        neckStitchIndices = loop,
        eyeMarginLeftIndices = IntArray(0),
        eyeMarginRightIndices = IntArray(0),
        lipFissureIndices = IntArray(0)
    )
}

/** Fitted MakeHuman lash cards; attributes follow the v84 lash mesh (t root→tip, across, ao, isUpper). */
internal fun buildMakeHumanLashes(asset: MakeHumanMesh, fit: SimilarityFit): DynamicGlMesh {
    val n = asset.vertexCount
    val pos = fittedCopy(asset, fit)
    val mesh = DynamicGlMesh(n, asset.indices.size)
    val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    val d = mesh.vertexData
    for (i in 0 until n) {
        val b = i * stride
        for (k in 0..2) { d[b + k] = pos[i * 3 + k]; d[b + 3 + k] = asset.normals[i * 3 + k] }
        val u = asset.uvs[i * 2]; val t = asset.uvs[i * 2 + 1].coerceIn(0f, 1f)
        val upper = u < 0.5f
        d[b + 6] = t
        d[b + 7] = (if (upper) u * 2f else u * 2f - 1f).coerceIn(0f, 1f)
        d[b + 8] = 0.72f + 0.28f * t
        d[b + 9] = if (upper) 1f else 0f
    }
    mesh.setIndices(ShortArray(asset.indices.size) { asset.indices[it].toShort() })
    mesh.uvData = glUvs(asset)
    mesh.commitVertices()
    return mesh
}
