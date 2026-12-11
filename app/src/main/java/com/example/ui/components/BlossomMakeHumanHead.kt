package com.example.ui.components

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
