package com.example.ui.components

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Two rest shapes on the same surface-net topology. Keep the original compressed
 * samples verbatim and solve only the mattress band against the free SDF. Switch
 * BEFORE skinning so the restored volume follows the joints in every frame.
 */
internal class BlossomMattressContact(mesh: DynamicGlMesh) {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val slot = IntArray(mesh.vertexCount) { -1 }
    private val vertices: IntArray
    private val loaded: FloatArray
    private var free: FloatArray? = null
    var unloaded = false
        private set

    // The table's contact shadow is baked into the occlusion of the skin that faces it (x, y, z, nz,
    // occlusion per vertex, in the On Back rest shape). Nothing rests on that skin on all fours.
    private val shadeSlot = IntArray(mesh.vertexCount) { -1 }
    private val shaded: IntArray
    private val shadeRest: FloatArray
    private var shadowLifted = false

    init {
        val data = mesh.vertexData
        var count = 0
        for (v in slot.indices) {
            val i = v * stride
            val y = data[i + 1]
            // Largest smooth intersection radius is .30 in the soft table zone.
            val band = if (y in -1.50f..0.32f && abs(data[i]) < 1.80f) 0.33f else 0.15f
            if (data[i + 5] < 0f && data[i + 2] < BlossomSdfBodyBuilder.mattressSurfaceZ(y) + band) {
                slot[v] = count++
            }
        }
        vertices = IntArray(count)
        loaded = FloatArray(count * 6)
        for (v in slot.indices) {
            val k = slot[v]
            if (k < 0) continue
            vertices[k] = v
            data.copyInto(loaded, k * 6, v * stride, v * stride + 6)
        }
        var shadedCount = 0
        for (v in shadeSlot.indices) {
            val i = v * stride
            // mattressContactAo is exactly 1 above the widest contact span (0.34) or facing away, and
            // infraglutealFoldAo outside the fold under each buttock.
            val y = data[i + 1]
            val underTable = data[i + 5] < -0.10f && data[i + 2] < BlossomSdfBodyBuilder.mattressSurfaceZ(y) + 0.345f
            val inFold = data[i + 5] < 0.15f && y in BlossomSdfBodyBuilder.INFRAGLUTEAL_FOLD_Y &&
                abs(data[i]) in BlossomSdfBodyBuilder.INFRAGLUTEAL_FOLD_AX && data[i + 2] < BlossomSdfBodyBuilder.INFRAGLUTEAL_FOLD_TOP_Z
            if (underTable || inFold) {
                shadeSlot[v] = shadedCount++
            }
        }
        shaded = IntArray(shadedCount)
        shadeRest = FloatArray(shadedCount * 5)
        for (v in shadeSlot.indices) {
            val k = shadeSlot[v]
            if (k < 0) continue
            shaded[k] = v
            captureShadePosition(k, v, data)
        }
    }

    private fun captureShadePosition(k: Int, v: Int, data: FloatArray) {
        val i = v * stride
        shadeRest[k * 5] = data[i]
        shadeRest[k * 5 + 1] = data[i + 1]
        shadeRest[k * 5 + 2] = data[i + 2]
        shadeRest[k * 5 + 3] = data[i + 5]
    }

    /**
     * Lifts the table's contact shadow on all fours and puts the stored value back On Back. The
     * stored value is read when the lift engages, after any later rewrite such as the neck stitch.
     */
    private fun updateShadow(state: VulvaDeformationState, pelvisRebuilt: Boolean, data: FloatArray): Boolean {
        val lift = state.allFoursMode
        if (lift == shadowLifted && !(lift && pelvisRebuilt)) return false
        if (lift) {
            if (!shadowLifted) for (k in shaded.indices) shadeRest[k * 5 + 4] = data[shaded[k] * stride + 8]
            for (k in shaded.indices) {
                val o = k * 5
                // The table's contact shadow and the fold the buttocks make where they roll onto it: on all fours that
                // fold's skin forms the tops of the buttocks, where its shadow ended in a line across both cheeks.
                val table = BlossomSdfBodyBuilder.mattressContactAo(
                    shadeRest[o], shadeRest[o + 1], shadeRest[o + 2], shadeRest[o + 3], state.betaSoftButtockTable
                ) * BlossomSdfBodyBuilder.infraglutealFoldAo(shadeRest[o], shadeRest[o + 1], shadeRest[o + 2], state.betaSoftButtockTable)
                data[shaded[k] * stride + 8] = (shadeRest[o + 4] / table.coerceAtLeast(0.5f)).coerceIn(shadeRest[o + 4], 1f)
            }
        } else {
            for (k in shaded.indices) data[shaded[k] * stride + 8] = shadeRest[k * 5 + 4]
        }
        shadowLifted = lift
        return true
    }

    /** Whether [update] is about to swap rest shapes, overwriting anything shaped on top of the last one. */
    fun willChange(state: VulvaDeformationState, pelvisRebuilt: Boolean): Boolean {
        val release = state.allFoursMode && state.astra.unloadAllFours
        return release != unloaded || (release && pelvisRebuilt)
    }

    fun update(
        state: VulvaDeformationState, pelvisRebuilt: Boolean, mesh: DynamicGlMesh,
        pelvis: BlossomSdfBodyBuilder.PelvisBetaCache, legs: BlossomSdfBodyBuilder.LegSkinCache,
        glutes: BlossomSdfBodyBuilder.GluteSkinCache, arms: BlossomArmIkRig.ArmSkinCache
    ): Boolean {
        val release = state.allFoursMode && state.astra.unloadAllFours
        if (pelvisRebuilt) {
            // Only the freshly rebuilt region is in bind space. The rest may be posed.
            for (v in pelvis.bodyVertIndices) {
                val k = slot[v]
                if (k >= 0) mesh.vertexData.copyInto(loaded, k * 6, v * stride, v * stride + 6)
                val s = shadeSlot[v]
                if (s >= 0) {
                    // Rebuilt in its rest shape with the table's shadow baked in again.
                    captureShadePosition(s, v, mesh.vertexData)
                    if (shadowLifted) shadeRest[s * 5 + 4] = mesh.vertexData[v * stride + 8]
                }
            }
            free = null
        }
        val shadowChanged = updateShadow(state, pelvisRebuilt, mesh.vertexData)
        if (!willChange(state, pelvisRebuilt)) return shadowChanged
        val source = if (release) free ?: project(state).also { free = it } else loaded
        for (k in vertices.indices) {
            source.copyInto(mesh.vertexData, vertices[k] * stride, k * 6, k * 6 + 6)
        }
        fun sync(indices: IntArray, rest: FloatArray) {
            for (i in indices.indices) {
                val k = slot[indices[i]]
                if (k >= 0) source.copyInto(rest, i * 6, k * 6, k * 6 + 6)
            }
        }
        sync(legs.bodyVertIndices, legs.bodyBasePosNorm)
        sync(glutes.bodyVertIndices, glutes.bodyRestPosNorm)
        sync(arms.bodyVertIndices, arms.bodyBasePosNorm)
        unloaded = release
        return true
    }

    private fun project(state: VulvaDeformationState): FloatArray {
        val result = loaded.copyOf()
        BlossomParallelWorkers.parallelFor(vertices.size, minChunk = 128) { _, start, end ->
            for (k in start until end) {
                val i = k * 6
                val x = loaded[i]
                val y = loaded[i + 1]
                val z = loaded[i + 2]
                fun distance(depth: Float, contact: Boolean) = BlossomSdfBodyBuilder.evaluateBodySdf(
                    x, y, depth, state.betaShortPerineum, state.betaSoftButtockTable,
                    state.betaRealismInferiorGlutealReconcile, state.betaRealismPerinealProportion, contact
                )
                // Preserve the original meshing residual. Fixed x/y keeps the
                // flattened patch from collapsing sideways at its perimeter.
                val target = distance(z, true)
                val pressure = target - distance(z, false)
                // In the back, points the table barely touched still need the free normal. Keeping the flattened one
                // beside released neighbours shaded as a pucker in the small of the back.
                val back = y in 1.50f..4.90f && abs(x) < 1.40f
                if (pressure <= 0.00005f && !back) continue
                var depth = z
                if (pressure > 0.00005f) {
                    var inside = z
                    var outside = z - 0.5f
                    if (distance(outside, false) < target) continue
                    repeat(12) {
                        val mid = (inside + outside) * 0.5f
                        if (distance(mid, false) < target) inside = mid else outside = mid
                    }
                    depth = (inside + outside) * 0.5f
                }
                val normal = BlossomSdfBodyBuilder.evaluateBodyNormal(
                    x, y, depth, 0.014f, state.betaShortPerineum, state.betaSoftButtockTable,
                    state.betaRealismInferiorGlutealReconcile, state.betaRealismPerinealProportion,
                    supineContact = false
                )
                // Fade at grazing angles where the posterior surface ceases to be a height field.
                val t = (-loaded[i + 5] / 0.5f).coerceIn(0f, 1f)
                var w = t * t * (3f - 2f * t)
                if (pressure <= 0.00005f) {
                    // Ease off up the flanks, toward the points above the table band that keep their normal,
                    // and down to the waist line.
                    val rise = ((z - BlossomSdfBodyBuilder.mattressSurfaceZ(y) - 0.03f) / 0.11f).coerceIn(0f, 1f)
                    val above = ((y - 1.50f) / 0.30f).coerceIn(0f, 1f)
                    w *= (1f - rise * rise * (3f - 2f * rise)) * above * above * (3f - 2f * above)
                }
                result[i + 2] = z + w * (depth - z)
                var length2 = 0f
                for (axis in 0..2) {
                    val j = i + 3 + axis
                    result[j] += w * (normal[axis] - loaded[j])
                    length2 += result[j] * result[j]
                }
                val length = sqrt(length2).coerceAtLeast(1e-6f)
                for (j in i + 3..i + 5) result[j] /= length
            }
        }
        return result
    }
}
// AI Studio sync refresh 2026-12-22
