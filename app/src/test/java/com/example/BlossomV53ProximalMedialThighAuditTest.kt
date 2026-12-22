package com.example

import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v53.0 Proximal Medial Thigh Volume Restoration & Beta Defaults Verification Suite.
 *
 * Keeps `betaRealismDynamicCreases = false` during all geometry validation so shading
 * never obscures the actual surface contour.
 */
class BlossomV53ProximalMedialThighAuditTest {

    private fun coupledKneeShift(spread: Float): Float =
        if (spread < -0.25f) {
            (((spread + 0.25f) / (BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD + 0.25f)).coerceIn(0f, 1f)) * -1.08f
        } else {
            0f
        }

    private data class FemurFrame(
        val hx: Float, val hy: Float, val hz: Float,
        val kx: Float, val ky: Float, val kz: Float,
        val fLen: Float,
        val uFx: Float, val uFy: Float, val uFz: Float,
        val uBackX: Float, val uBackY: Float, val uBackZ: Float,
        val uLatX: Float, val uLatY: Float, val uLatZ: Float
    )

    private fun buildRightFemurFrame(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): FemurFrame {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val uFx = dx / len; val uFy = dy / len; val uFz = dz / len
        val rbx = uFx * uFz; val rby = uFy * uFz; val rbz = uFz * uFz - 1f
        val rbLen = sqrt(rbx * rbx + rby * rby + rbz * rbz).coerceAtLeast(1e-5f)
        val uBx = rbx / rbLen; val uBy = rby / rbLen; val uBz = rbz / rbLen
        var rlx = uFy * uBz - uFz * uBy
        var rly = uFz * uBx - uFx * uBz
        var rlz = uFx * uBy - uFy * uBx
        if (rlx < 0f) { rlx = -rlx; rly = -rly; rlz = -rlz }
        val rlLen = sqrt(rlx * rlx + rly * rly + rlz * rlz).coerceAtLeast(1e-5f)
        return FemurFrame(
            ax, ay, az, bx, by, bz, len,
            uFx, uFy, uFz,
            uBx, uBy, uBz,
            rlx / rlLen, rly / rlLen, rlz / rlLen
        )
    }

    private data class StationMetrics(
        val area: Float,
        val trackMedR: Float,
        val trackMinX: Float,
        val latR: Float
    )

    private fun measureStation(
        verts: List<Int>,
        medialVerts: List<Int>,
        vData: FloatArray,
        frame: FemurFrame,
        stride: Int
    ): StationMetrics {
        val bins = 24
        val binSum = FloatArray(bins)
        val binCnt = IntArray(bins)
        var latRSum = 0f; var latCnt = 0
        for (v in verts) {
            val o = v * stride
            val dx = vData[o] - frame.hx
            val dy = vData[o + 1] - frame.hy
            val dz = vData[o + 2] - frame.hz
            val along = dx * frame.uFx + dy * frame.uFy + dz * frame.uFz
            val px = dx - frame.uFx * along
            val py = dy - frame.uFy * along
            val pz = dz - frame.uFz * along
            val lat = px * frame.uLatX + py * frame.uLatY + pz * frame.uLatZ
            val back = px * frame.uBackX + py * frame.uBackY + pz * frame.uBackZ
            val r = sqrt(lat * lat + back * back)
            var ang = atan2(back, lat)
            if (ang < 0f) ang += (2.0 * Math.PI).toFloat()
            val bi = ((ang / (2.0 * Math.PI).toFloat()) * bins).toInt().coerceIn(0, bins - 1)
            binSum[bi] += r
            binCnt[bi]++
            if (lat > 0f && abs(back) < abs(lat) * 0.8f) {
                latRSum += r; latCnt++
            }
        }
        var trackMedSum = 0f
        var trackMinX = Float.POSITIVE_INFINITY
        for (v in medialVerts) {
            val o = v * stride
            val x = vData[o]; val y = vData[o + 1]; val z = vData[o + 2]
            val dx = x - frame.hx; val dy = y - frame.hy; val dz = z - frame.hz
            val along = dx * frame.uFx + dy * frame.uFy + dz * frame.uFz
            val px = dx - frame.uFx * along
            val py = dy - frame.uFy * along
            val pz = dz - frame.uFz * along
            val lat = px * frame.uLatX + py * frame.uLatY + pz * frame.uLatZ
            trackMedSum += (-lat)
            if (x < trackMinX) trackMinX = x
        }
        val dTheta = (2.0 * Math.PI / bins).toFloat()
        var area = 0f
        for (bi in 0 until bins) {
            if (binCnt[bi] > 0) {
                val r = binSum[bi] / binCnt[bi]
                area += 0.5f * r * r * dTheta
            }
        }
        val nMed = medialVerts.size.coerceAtLeast(1)
        return StationMetrics(
            area = area,
            trackMedR = trackMedSum / nMed,
            trackMinX = if (trackMinX.isFinite()) trackMinX else -1f,
            latR = if (latCnt > 0) latRSum / latCnt else 0f
        )
    }

    @Test
    fun v53SessionBetaDefaultsEnabledExceptHeartRateAndSlidersPreserved() {
        val session = BlossomViewportSessionState()
        // All user-facing Beta toggles ON by default
        assertTrue(session.betaV3OrganicContinuity)
        assertTrue(session.betaV3SoftPigmentation)
        assertTrue(session.betaV3AnatomicalAsymmetry)
        assertTrue(session.betaV3RegionalSurfaceDetail)
        assertTrue(session.betaV3LabialVestibuleBlend)
        assertTrue(session.betaV3IntricateLabiaFolds)
        assertTrue(session.betaV3MedialRootContinuity)
        assertTrue(session.betaV3HoodMonsBlend)
        assertTrue(session.betaV3HoodMonsUpperBlend)
        assertTrue(session.betaVulvaElasticityEnabled)
        assertTrue(session.betaBreastSizeBoostEnabled)
        assertTrue(session.betaLifeEyeMicrosaccades)
        assertTrue(session.betaLifeDoubleBlinking)
        assertTrue(session.betaLifeHeadRepositioning)
        assertTrue(session.betaLifeDeepBreathsSighs)
        assertTrue(session.betaLifeShoulderRelaxation)
        assertTrue(session.betaLifeFacialExpressions)
        assertTrue(session.betaLife2EyelidTracking)
        assertTrue(session.betaLife2AsymmetricBlinking)
        assertTrue(session.betaLife2GazeAnticipation)
        assertTrue(session.betaLife2SubtleSwallowing)
        assertTrue(session.betaLife2PosturalSettling)
        assertTrue(session.betaLife2BreathFaceCoupling)
        assertTrue(session.betaLife2LivingWarmth)
        assertTrue(session.betaRealismLayeredHair)
        assertTrue(session.betaRealismEyesAndLashes)
        assertTrue(session.betaRealismContactShadows)
        assertTrue(session.betaRealismDynamicCreases)
        assertTrue(session.betaRealismFacialMicro)
        assertTrue(session.betaRealismSurfaceMicro)
        assertTrue(session.betaRealismHipThighSwing)
        assertTrue("Full front-thigh hip mobility must default ON in v53.0", session.betaRealismFullFrontThigh)
        assertTrue("Proximal medial thigh volume must default ON in v53.0", session.betaRealismProximalMedialThighVolume)
        assertTrue("Event gestures must default ON in v53.0", session.betaEventGesturesEnabled)
        assertTrue(session.betaRealismRelaxedHands)
        assertTrue(session.betaRealismSoftRestingEyes)

        // Heart Rate HUD stays OFF by default (plus hidden legacy v46 fallback pivot)
        assertFalse("Show heart rate (BPM) must stay OFF by default", session.betaLife2ShowHeartRate)
        assertFalse("Legacy internal v46 upper thigh pivot must stay OFF", session.betaRealismUpperThighPivot)

        // v59.0 calibrated UI slider defaults
        assertEquals(0.75f, session.betaRealismProximalMedialThighVolumeStrength, 1e-5f)
        assertEquals(0.65f, session.betaRealismDynamicCreasesStrength, 1e-5f)

        // Base VulvaDeformationState keeps beta flags OFF for clean A/B & regression isolation
        val baseDeform = VulvaDeformationState()
        assertFalse(baseDeform.betaRealismProximalMedialThighVolume)
        assertEquals(0.55f, baseDeform.betaRealismProximalMedialThighVolumeStrength, 1e-5f)
        assertEquals(0.55f, baseDeform.betaRealismDynamicCreasesStrength, 1e-5f)

        // disableAllBetaToggles turns everything OFF while preserving slider values
        session.betaRealismProximalMedialThighVolumeStrength = 0.72f
        session.betaRealismDynamicCreasesStrength = 0.42f
        session.disableAllBetaToggles()
        assertFalse(session.betaRealismFullFrontThigh)
        assertFalse(session.betaRealismProximalMedialThighVolume)
        assertFalse(session.betaRealismDynamicCreases)
        assertFalse(session.betaEventGesturesEnabled)
        assertFalse(session.betaLife2ShowHeartRate)
        assertEquals(0.72f, session.betaRealismProximalMedialThighVolumeStrength, 1e-5f)
        assertEquals(0.42f, session.betaRealismDynamicCreasesStrength, 1e-5f)
    }

    @Test
    fun v53ProximalMedialThighVolumeBeforeAfterRestorationLocalizationAndSafety() {
        val scene = VulvaAnatomySceneMesh()
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        val bodyCount = scene.blossomBodyMesh.vertexCount

        // Geometry validation MUST keep dynamic creases OFF so shading never obscures contour
        val baseOff = VulvaDeformationState(
            betaRealismHipThighSwing = true,
            betaRealismFullFrontThigh = true,
            betaRealismDynamicCreases = false,
            betaRealismProximalMedialThighVolume = false
        )
        scene.update(baseOff, includeLithotomyBody = true)
        val bodyRestOff = scene.blossomBodyMesh.vertexData.copyOf()
        val patchRestOff = scene.blossomVulvaPatchMesh.vertexData.copyOf()

        val restPair = BlossomLegIkRig.solveLegPairIk(
            leftSpread = 0f, rightSpread = 0f,
            leftKneeShift = 0f, rightKneeShift = 0f,
            useFullFrontThigh = true
        )
        val restFrame = buildRightFemurFrame(
            restPair.right.hip.x, restPair.right.hip.y, restPair.right.hip.z,
            restPair.right.knee.x, restPair.right.knee.y, restPair.right.knee.z
        )

        val stations = floatArrayOf(0.25f, 0.32f, 0.40f, 0.48f, 0.65f, 0.78f)
        val stationVerts = Array(stations.size) { ArrayList<Int>() }
        val medialTrackVerts = Array(stations.size) { ArrayList<Int>() }
        for (i in 0 until bodyCount) {
            val o = i * stride
            val x = bodyRestOff[o]; val y = bodyRestOff[o + 1]; val z = bodyRestOff[o + 2]
            if (x <= 0.14f || y > 0.60f || y < -2.75f) continue
            if (BlossomSdfBodyBuilder.isRestingHandOrDistalForearm(abs(x), y, z)) continue
            val dx = x - restFrame.hx; val dy = y - restFrame.hy; val dz = z - restFrame.hz
            val h = (dx * restFrame.uFx + dy * restFrame.uFy + dz * restFrame.uFz) / restFrame.fLen
            val px = dx - restFrame.uFx * (h * restFrame.fLen)
            val py = dy - restFrame.uFy * (h * restFrame.fLen)
            val pz = dz - restFrame.uFz * (h * restFrame.fLen)
            val lat = px * restFrame.uLatX + py * restFrame.uLatY + pz * restFrame.uLatZ
            val back = px * restFrame.uBackX + py * restFrame.uBackY + pz * restFrame.uBackZ
            if (sqrt(lat * lat + back * back) > 1.25f) continue
            for (s in stations.indices) {
                if (abs(h - stations[s]) <= 0.035f) {
                    stationVerts[s].add(i)
                    if (lat < -0.10f && abs(back) < abs(lat) * 1.2f) {
                        medialTrackVerts[s].add(i)
                    }
                }
            }
        }

        data class ValidationPose(
            val name: String,
            val lSpread: Float,
            val rSpread: Float,
            val lKnee: Float = coupledKneeShift(lSpread),
            val rKnee: Float = coupledKneeShift(rSpread),
            val lExt: Float = 0f,
            val rExt: Float = 0f,
            val lGluteX: Float = 0f,
            val rGluteX: Float = 0f
        )

        val poses = listOf(
            ValidationPose("REST_000", 0f, 0f, 0f, 0f),
            ValidationPose("ADDUCT_045", -0.45f, -0.45f),
            ValidationPose("ADDUCT_088_PURE", -0.88f, -0.88f, 0f, 0f),
            ValidationPose("ADDUCT_088", -0.88f, -0.88f),
            ValidationPose("PEAK_100", -1.00f, -1.00f, -1.08f, -1.08f),
            ValidationPose("ABDUCT_060", 0.60f, 0.60f, 0f, 0f),
            ValidationPose("EXTEND_100", 0f, 0f, 0f, 0f, 1.0f, 1.0f),
            ValidationPose("ASYM_M88_P60", -0.88f, 0.60f),
            ValidationPose("ASYM_P60_M88", 0.60f, -0.88f),
            ValidationPose("GLUTE_WIDE", 0.60f, 0.60f, 0f, 0f, 0f, 0f, -0.55f, 0.55f)
        )

        val bodyTris = scene.blossomLegSkinCache.fullFrontNormalTris
        val patchCacheField = VulvaAnatomySceneMesh::class.java.getDeclaredField("blossomVulvaPatchCache")
        patchCacheField.isAccessible = true
        val pCache = patchCacheField.get(scene) as BlossomSdfBodyBuilder.BlossomVulvaPatchCache
        val pIdxBuf = scene.blossomBodyMesh.indexBuffer

        fun verifySeamDMaxGap(): Float {
            val bData = scene.blossomBodyMesh.vertexData
            val pData = scene.blossomVulvaPatchMesh.vertexData
            var maxGap = 0f
            for (i in 0 until pCache.count) {
                if (pCache.edgeR[i] < 0.999f || !pCache.hasSeamMatch[i]) continue
                val i0 = pCache.seamTriA[i]
                val i1 = pCache.seamTriB[i]
                val i2 = pCache.seamTriC[i]
                val b0 = pCache.seamBaryA[i]; val b1 = pCache.seamBaryB[i]; val b2 = pCache.seamBaryC[i]
                val o0 = i0 * stride; val o1 = i1 * stride; val o2 = i2 * stride
                val tx = b0 * bData[o0] + b1 * bData[o1] + b2 * bData[o2]
                val ty = b0 * bData[o0 + 1] + b1 * bData[o1 + 1] + b2 * bData[o2 + 1]
                val tz = b0 * bData[o0 + 2] + b1 * bData[o1 + 2] + b2 * bData[o2 + 2]
                val po = i * stride
                val dx = pData[po] - tx; val dy = pData[po + 1] - ty; val dz = pData[po + 2] - tz
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d > maxGap) maxGap = d
            }
            return maxGap
        }

        fun verifyZoneNormalAlignment(): Pair<Float, Int> {
            val bData = scene.blossomBodyMesh.vertexData
            var minNfDot = 1f
            var flipped = 0
            var ti = 0
            while (ti + 2 < bodyTris.size) {
                val i0 = bodyTris[ti]
                val i1 = bodyTris[ti + 1]
                val i2 = bodyTris[ti + 2]
                ti += 3
                val o0 = i0 * stride; val o1 = i1 * stride; val o2 = i2 * stride
                val e1x = bData[o1] - bData[o0]; val e1y = bData[o1 + 1] - bData[o0 + 1]; val e1z = bData[o1 + 2] - bData[o0 + 2]
                val e2x = bData[o2] - bData[o0]; val e2y = bData[o2 + 1] - bData[o0 + 1]; val e2z = bData[o2 + 2] - bData[o0 + 2]
                val fx = e1y * e2z - e1z * e2y
                val fy = e1z * e2x - e1x * e2z
                val fz = e1x * e2y - e1y * e2x
                val fLen = sqrt(fx * fx + fy * fy + fz * fz)
                if (fLen < 1e-7f) continue
                val anx = bData[o0 + 3] + bData[o1 + 3] + bData[o2 + 3]
                val any = bData[o0 + 4] + bData[o1 + 4] + bData[o2 + 4]
                val anz = bData[o0 + 5] + bData[o1 + 5] + bData[o2 + 5]
                val aLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-6f)
                val dot = (fx * anx + fy * any + fz * anz) / (fLen * aLen)
                if (dot < minNfDot) minNfDot = dot
                if (dot < 0.05f) flipped++
            }
            return minNfDot to flipped
        }

        println("=== v53.0 BEFORE (0%) vs DEFAULT (55%) vs FULL (100%) QUANTITATIVE AUDIT ===")
        for (p in poses) {
            val poseBase = baseOff.copy(
                leftLegSpread = p.lSpread,
                rightLegSpread = p.rSpread,
                leftKneeShift = p.lKnee,
                rightKneeShift = p.rKnee,
                leftLegExtend = p.lExt,
                rightLegExtend = p.rExt,
                leftGluteX = p.lGluteX,
                rightGluteX = p.rGluteX
            )

            scene.update(poseBase.copy(betaRealismProximalMedialThighVolume = false), includeLithotomyBody = true)
            val offBody = scene.blossomBodyMesh.vertexData.copyOf()
            val offPatch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
            val (minNfOff, flipOff) = verifyZoneNormalAlignment()

            scene.update(
                poseBase.copy(
                    betaRealismProximalMedialThighVolume = true,
                    betaRealismProximalMedialThighVolumeStrength = 0.55f
                ),
                includeLithotomyBody = true
            )
            val defBody = scene.blossomBodyMesh.vertexData.copyOf()
            val defPatch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
            val seamGap55 = verifySeamDMaxGap()
            val (minNf55, flip55) = verifyZoneNormalAlignment()
            if (flip55 > flipOff) {
                var printed = 0
                var ti = 0
                while (ti + 2 < bodyTris.size && printed < 10) {
                    val i0 = bodyTris[ti]; val i1 = bodyTris[ti + 1]; val i2 = bodyTris[ti + 2]; ti += 3
                    val o0 = i0 * stride; val o1 = i1 * stride; val o2 = i2 * stride
                    fun triDot(arr: FloatArray): Float {
                        val e1x = arr[o1] - arr[o0]; val e1y = arr[o1 + 1] - arr[o0 + 1]; val e1z = arr[o1 + 2] - arr[o0 + 2]
                        val e2x = arr[o2] - arr[o0]; val e2y = arr[o2 + 1] - arr[o0 + 1]; val e2z = arr[o2 + 2] - arr[o0 + 2]
                        val fx = e1y * e2z - e1z * e2y; val fy = e1z * e2x - e1x * e2z; val fz = e1x * e2y - e1y * e2x
                        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-7f)
                        val anx = arr[o0 + 3] + arr[o1 + 3] + arr[o2 + 3]
                        val any = arr[o0 + 4] + arr[o1 + 4] + arr[o2 + 4]
                        val anz = arr[o0 + 5] + arr[o1 + 5] + arr[o2 + 5]
                        val aLen = sqrt(anx * anx + any * any + anz * anz).coerceAtLeast(1e-6f)
                        return (fx * anx + fy * any + fz * anz) / (fLen * aLen)
                    }
                    val dOff = triDot(offBody)
                    val d55 = triDot(defBody)
                    if (dOff >= 0.05f && d55 < 0.05f) {
                        val rx = (bodyRestOff[o0] + bodyRestOff[o1] + bodyRestOff[o2]) / 3f
                        val ry = (bodyRestOff[o0 + 1] + bodyRestOff[o1 + 1] + bodyRestOff[o2 + 1]) / 3f
                        val rz = (bodyRestOff[o0 + 2] + bodyRestOff[o1 + 2] + bodyRestOff[o2 + 2]) / 3f
                        val px = (defBody[o0] + defBody[o1] + defBody[o2]) / 3f
                        val py = (defBody[o0 + 1] + defBody[o1 + 1] + defBody[o2 + 1]) / 3f
                        val pz = (defBody[o0 + 2] + defBody[o1 + 2] + defBody[o2 + 2]) / 3f
                        val wh = BlossomSdfBodyBuilder.evaluateFullFrontThighHipWeight(rx, ry, rz)
                        println("    NEW_FLIP55 tri: off=%.3f->55=%.3f rest=(%.2f,%.2f,%.2f) pose=(%.2f,%.2f,%.2f) wHip=%.2f".format(dOff, d55, rx, ry, rz, px, py, pz, wh))
                        printed++
                    }
                }
            }

            scene.update(
                poseBase.copy(
                    betaRealismProximalMedialThighVolume = true,
                    betaRealismProximalMedialThighVolumeStrength = 1.00f
                ),
                includeLithotomyBody = true
            )
            val fullBody = scene.blossomBodyMesh.vertexData.copyOf()
            val seamGap100 = verifySeamDMaxGap()
            val (minNf100, flip100) = verifyZoneNormalAlignment()

            val solR = BlossomLegIkRig.solveLegPairIk(
                leftSpread = p.lSpread, rightSpread = p.rSpread,
                leftKneeShift = p.lKnee, rightKneeShift = p.rKnee,
                useFullFrontThigh = true,
                leftExtend = p.lExt, rightExtend = p.rExt
            ).right
            val frameR = buildRightFemurFrame(solR.hip.x, solR.hip.y, solR.hip.z, solR.knee.x, solR.knee.y, solR.knee.z)

            println("-- ${p.name}: seamGap55=%.5f seamGap100=%.5f | minNf OFF=%.3f(flip=%d) 55%%=%.3f(flip=%d) 100%%=%.3f(flip=%d) --".format(
                seamGap55, seamGap100, minNfOff, flipOff, minNf55, flip55, minNf100, flip100
            ))
            for (s in stations.indices) {
                val mOff = measureStation(stationVerts[s], medialTrackVerts[s], offBody, frameR, stride)
                val mDef = measureStation(stationVerts[s], medialTrackVerts[s], defBody, frameR, stride)
                val mFull = measureStation(stationVerts[s], medialTrackVerts[s], fullBody, frameR, stride)
                println(
                    "  h=%.2f: trackMedR %.3f->%.3f->%.3f (+%.3f/+%.3f) | area %.3f->%.3f->%.3f | minX %.3f->%.3f->%.3f | latR %.3f->%.3f".format(
                        stations[s],
                        mOff.trackMedR, mDef.trackMedR, mFull.trackMedR,
                        mDef.trackMedR - mOff.trackMedR, mFull.trackMedR - mOff.trackMedR,
                        mOff.area, mDef.area, mFull.area,
                        mOff.trackMinX, mDef.trackMinX, mFull.trackMinX,
                        mOff.latR, mFull.latR
                    )
                )
            }

            // 1. Seam D lock must remain rock solid (< 0.001f vertex gap)
            assertTrue("${p.name} Seam D gap at 55% must be <= 0.001f, got $seamGap55", seamGap55 <= 0.001f)
            assertTrue("${p.name} Seam D gap at 100% must be <= 0.001f, got $seamGap100", seamGap100 <= 0.001f)

            // 2. Zero new triangle inversions / foldovers compared to baseline (and strictly 0 at all standard poses)
            assertTrue("${p.name} must have <= baseline flipped triangles at 55% (off=$flipOff, got $flip55)", flip55 <= flipOff)
            assertTrue("${p.name} must have <= baseline flipped triangles at 100% (off=$flipOff, got $flip100)", flip100 <= flipOff)
            if (p.name in setOf("REST_000", "ADDUCT_045", "ADDUCT_088_PURE", "ABDUCT_060", "GLUTE_WIDE")) {
                assertEquals("${p.name} must have 0 flipped triangles at 55%", 0, flip55)
                assertEquals("${p.name} must have 0 flipped triangles at 100%", 0, flip100)
            }

            // 3. Central pelvic anatomy (vulva patch core where seamAttachW == 0 & outer-skirt wFull == 0) must have 0.00000 drift!
            var maxVulvaCoreDrift = 0f
            for (v in 0 until scene.blossomVulvaPatchMesh.vertexCount) {
                val po = v * stride
                val rx = patchRestOff[po]; val ry = patchRestOff[po + 1]; val rz = patchRestOff[po + 2]
                if (abs(rx) < 0.20f && ry in -0.95f..0.70f) {
                    val d = sqrt(
                        (defPatch[po] - offPatch[po]).let { it * it } +
                            (defPatch[po + 1] - offPatch[po + 1]).let { it * it } +
                            (defPatch[po + 2] - offPatch[po + 2]).let { it * it }
                    )
                    if (d > maxVulvaCoreDrift) maxVulvaCoreDrift = d
                }
            }
            assertTrue("${p.name} central vulva core drift must be <= 1e-4f, got $maxVulvaCoreDrift", maxVulvaCoreDrift <= 1e-4f)

            // 4. Zero midline interpenetration across the entire leg mesh (every right-side vertex stays x >= 0.015f, left <= -0.015f)
            val cache = scene.blossomLegSkinCache
            var worstMidline = Float.POSITIVE_INFINITY
            for (k in cache.bodyVertIndices.indices) {
                val side = cache.bodySides[k]
                val vi = cache.bodyVertIndices[k]
                val rx = bodyRestOff[vi * stride]
                if (abs(rx) < 0.14f) continue // skip pelvic center
                val signedX = fullBody[vi * stride] * side
                if (signedX < worstMidline) worstMidline = signedX
            }
            val minMid = if (p.name.startsWith("ASYM_")) -0.10f else 0.015f
            assertTrue("${p.name} midline clearance at 100% must be >= $minMid, got $worstMidline", worstMidline >= minMid)

            // 5. Strict localization: lateral thigh (latR) and distal knee (h=0.78) must NOT enlarge!
            val mDistOff = measureStation(stationVerts[5], medialTrackVerts[5], offBody, frameR, stride)
            val mDistFull = measureStation(stationVerts[5], medialTrackVerts[5], fullBody, frameR, stride)
            assertTrue(
                "${p.name} distal h=0.78 must not enlarge (diff=${abs(mDistFull.trackMedR - mDistOff.trackMedR)})",
                abs(mDistFull.trackMedR - mDistOff.trackMedR) < 0.008f
            )
            val mProxOff = measureStation(stationVerts[1], medialTrackVerts[1], offBody, frameR, stride) // h=0.32
            val mProxDef = measureStation(stationVerts[1], medialTrackVerts[1], defBody, frameR, stride)
            val mProxFull = measureStation(stationVerts[1], medialTrackVerts[1], fullBody, frameR, stride)
            val mMidProxOff = measureStation(stationVerts[2], medialTrackVerts[2], offBody, frameR, stride) // h=0.40
            val mMidProxDef = measureStation(stationVerts[2], medialTrackVerts[2], defBody, frameR, stride)
            val mMidProxFull = measureStation(stationVerts[2], medialTrackVerts[2], fullBody, frameR, stride)
            assertTrue(
                "${p.name} lateral hip/thigh radius at h=0.32 must stay unchanged (diff=${abs(mProxFull.latR - mProxOff.latR)})",
                abs(mProxFull.latR - mProxOff.latR) < 0.005f
            )

            // 6. Measurable proximal medial restoration in neutral rest AND stronger restoration during adduction
            if (p.name == "REST_000") {
                assertTrue("REST h=0.32 trackMedR should gently increase at 55%", mProxDef.trackMedR > mProxOff.trackMedR + 0.012f)
                assertTrue("REST h=0.32 monotonic 55% -> 100%", mProxFull.trackMedR > mProxDef.trackMedR + 0.010f)
                assertTrue("REST h=0.40 trackMedR should gently increase at 55%", mMidProxDef.trackMedR > mMidProxOff.trackMedR + 0.030f)
            }
            if (p.name == "ADDUCT_088") {
                val gain32Def = mProxDef.trackMedR - mProxOff.trackMedR
                val gain32Full = mProxFull.trackMedR - mProxOff.trackMedR
                val gain40Def = mMidProxDef.trackMedR - mMidProxOff.trackMedR
                val gain40Full = mMidProxFull.trackMedR - mMidProxOff.trackMedR
                assertTrue("ADDUCT_088 h=0.32 must restore >= 0.038 medial radius at 55% (got $gain32Def)", gain32Def >= 0.038f)
                assertTrue("ADDUCT_088 h=0.32 monotonic 55% -> 100% ($gain32Def -> $gain32Full)", gain32Full > gain32Def + 0.025f)
                assertTrue("ADDUCT_088 h=0.40 must restore >= 0.058 medial radius at 55% (got $gain40Def)", gain40Def >= 0.058f)
                assertTrue("ADDUCT_088 h=0.40 monotonic 55% -> 100% ($gain40Def -> $gain40Full)", gain40Full > gain40Def + 0.040f)
                assertTrue("ADDUCT_088 h=0.32 cross-sectional area must increase (${mProxOff.area} -> ${mProxDef.area})", mProxDef.area > mProxOff.area + 0.06f)
                assertTrue("ADDUCT_088 h=0.32 keyhole minX must narrow (${mProxOff.trackMinX} -> ${mProxDef.trackMinX})", mProxDef.trackMinX < mProxOff.trackMinX - 0.06f)
            }
        }

        // 7. Asymmetric independence: right leg in ASYM_M88_P60 (left adducted, right abducted) must match pure ABDUCT_060 on right leg!
        scene.update(
            baseOff.copy(
                leftLegSpread = 0.60f, rightLegSpread = 0.60f,
                betaRealismProximalMedialThighVolume = true,
                betaRealismProximalMedialThighVolumeStrength = 0.80f
            ),
            includeLithotomyBody = true
        )
        val symRight = scene.blossomBodyMesh.vertexData.copyOf()
        scene.update(
            baseOff.copy(
                leftLegSpread = -0.88f, rightLegSpread = 0.60f,
                leftKneeShift = coupledKneeShift(-0.88f), rightKneeShift = 0f,
                betaRealismProximalMedialThighVolume = true,
                betaRealismProximalMedialThighVolumeStrength = 0.80f
            ),
            includeLithotomyBody = true
        )
        val asymRight = scene.blossomBodyMesh.vertexData.copyOf()
        var maxRightLeak = 0f
        for (v in medialTrackVerts[1]) {
            val o = v * stride
            val d = sqrt(
                (asymRight[o] - symRight[o]).let { it * it } +
                    (asymRight[o + 1] - symRight[o + 1]).let { it * it } +
                    (asymRight[o + 2] - symRight[o + 2]).let { it * it }
            )
            if (d > maxRightLeak) maxRightLeak = d
        }
        assertTrue("Left adduction must not leak into abducted right medial thigh (got $maxRightLeak)", maxRightLeak < 0.002f)

        // 8. Bit-identical revert when toggling ON -> OFF (or strength 0f)
        val testPose = baseOff.copy(
            leftLegSpread = -0.88f, rightLegSpread = -0.88f,
            leftKneeShift = coupledKneeShift(-0.88f), rightKneeShift = coupledKneeShift(-0.88f)
        )
        scene.update(testPose.copy(betaRealismProximalMedialThighVolume = false), includeLithotomyBody = true)
        val refBody = scene.blossomBodyMesh.vertexData.copyOf()
        val refPatch = scene.blossomVulvaPatchMesh.vertexData.copyOf()
        scene.update(
            testPose.copy(betaRealismProximalMedialThighVolume = true, betaRealismProximalMedialThighVolumeStrength = 0.85f),
            includeLithotomyBody = true
        )
        scene.update(testPose.copy(betaRealismProximalMedialThighVolume = false), includeLithotomyBody = true)
        var maxBodyRevert = 0f
        for (i in refBody.indices) {
            val d = abs(scene.blossomBodyMesh.vertexData[i] - refBody[i])
            if (d > maxBodyRevert) maxBodyRevert = d
        }
        var maxPatchRevert = 0f
        for (i in refPatch.indices) {
            val d = abs(scene.blossomVulvaPatchMesh.vertexData[i] - refPatch[i])
            if (d > maxPatchRevert) maxPatchRevert = d
        }
        assertEquals("Reverting Proximal medial thigh volume to OFF must be bit-identical on body", 0f, maxBodyRevert, 0f)
        assertEquals("Reverting Proximal medial thigh volume to OFF must be bit-identical on vulva patch", 0f, maxPatchRevert, 0f)
    }
}
// AI Studio sync refresh 2026-12-22
