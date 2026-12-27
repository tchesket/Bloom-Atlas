package com.example

import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.BlossomCanalToyBuilder.PENIS
import com.example.ui.components.BlossomInvoluntaryLegs
import com.example.ui.components.PenisArousal
import com.example.ui.components.PenisCervixPress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class BlossomPenisTest {

    @Test
    fun itStartsHoveringWithAGapAndReachesTheCervix() {
        val start = BlossomCanalToyBuilder.startInsert(PENIS)
        val gap = -BlossomCanalToyBuilder.tipDepth(PENIS, start)
        // About 2-3 cm (a unit is about 11 cm) between the tip and her opening.
        assertTrue("a visible gap: $gap", gap in 0.18f..0.30f)
        assertFalse(BlossomCanalToyBuilder.isInside(PENIS, start))
        assertEquals("hovering it holds nothing open", 0f, BlossomCanalToyBuilder.openingRadius(PENIS, start), 0f)
        assertEquals("nor stirs her", 0f, BlossomCanalToyBuilder.stimulusLevel(PENIS, start, 1f, false), 0f)
        assertEquals(0f, BlossomCanalToyBuilder.penetration(PENIS, start), 0f)
        // The other items still start just in.
        assertEquals(0f, BlossomCanalToyBuilder.startInsert(BlossomCanalToyBuilder.DILDO), 0f)
        // It goes further than the dildo: on to her cervix, and a little past as it tents the vault.
        val cervix = BlossomCanalToyBuilder.tipDepth(PENIS, BlossomCanalToyBuilder.PENIS_CERVIX_INSERT)
        assertTrue(cervix > BlossomCanalToyBuilder.tipDepth(BlossomCanalToyBuilder.DILDO, 1f))
        assertTrue(BlossomCanalToyBuilder.tipDepth(PENIS, 9f) > cervix)
        assertEquals(1f, BlossomCanalToyBuilder.penetration(PENIS, BlossomCanalToyBuilder.PENIS_MAX_INSERT), 1e-6f)
        assertEquals(BlossomCanalToyBuilder.PENIS_MAX_INSERT, BlossomCanalToyBuilder.applyDrag(PENIS, 1.2f, 5f), 0f)
        assertEquals(start, BlossomCanalToyBuilder.applyDrag(PENIS, 0f, -5f), 0f)
    }

    @Test
    fun theFirstPushInMeetsALittleResistanceAndSoDoesTheCervix() {
        val d = 0.01f
        fun give(at: Float) = (BlossomCanalToyBuilder.applyDrag(PENIS, at, d) - at) / d
        val inAir = give(-0.4f)
        val atEntry = give(BlossomCanalToyBuilder.PENIS_AT_OPENING + 0.05f)
        val wellIn = give(0.6f)
        val onCervix = give(BlossomCanalToyBuilder.PENIS_CERVIX_INSERT + 0.05f)
        assertEquals("free in the air", 1f, inAir, 1e-4f)
        assertTrue("held back as the tip first opens her: $atEntry", atEntry in 0.35f..0.7f)
        assertTrue("slides once in: $wellIn", wellIn > 0.95f)
        assertTrue("pushing on into her cervix is harder: $onCervix", onCervix < 0.6f)
        // Pulling back is never held.
        assertEquals(-d, BlossomCanalToyBuilder.applyDrag(PENIS, 0.0f, -d) - 0.0f, 1e-6f)
    }

    /** Thrusts between [lo] and [hi] at [hz] for [seconds]; returns the buzz samples and when he came (ms, or -1). */
    private fun thrust(a: PenisArousal, seconds: Float, hz: Float, lo: Float, hi: Float, t0Ms: Long = 0L): Pair<List<Float>, Long> {
        val dt = 1f / 60f
        var t = 0f
        var prev = lo
        val buzz = ArrayList<Float>()
        var came = -1L
        while (t < seconds) {
            t += dt
            val ins = lo + (hi - lo) * 0.5f * (1f - kotlin.math.cos(2f * Math.PI.toFloat() * hz * t))
            val speed = (ins - prev) / dt
            prev = ins
            val now = t0Ms + (t * 1000f).toLong()
            if (a.step(ins, speed, dt, now, mayCome = true) && came < 0L) came = now
            buzz.add(a.buzz)
        }
        return buzz to came
    }

    @Test
    fun thePhoneHumsLightThenStrongAndHeComesOnAPushIn() {
        val a = PenisArousal()
        val (buzz, came) = thrust(a, 12f, 1.2f, 0.05f, 0.9f)
        assertTrue("he comes from quick deep thrusts", came > 0L)
        val early = buzz.subList(30, 120).maxOrNull()!!
        val idxCome = (came / (1000f / 60f)).toInt()
        val nearEnd = buzz.subList(maxOf(0, idxCome - 50), idxCome - 1).maxOrNull()!!
        assertTrue("light at first: $early", early in 0.05f..0.3f)
        assertTrue("strong right before he comes: $nearEnd", nearEnd > 0.6f)
        // He comes on the way in, deep in her.
        val tCome = (came - 0) / 1000f
        val insAtCome = 0.05f + 0.85f * 0.5f * (1f - kotlin.math.cos(2f * Math.PI.toFloat() * 1.2f * tCome))
        assertTrue("deep in her as he comes: $insAtCome", insAtCome > 0.55f)
    }

    @Test
    fun heldStillTheHumDiesWithinAMoment() {
        val a = PenisArousal()
        thrust(a, 4f, 1.2f, 0.05f, 0.9f)
        assertTrue(a.buzz > 0.05f)
        var t = 0f
        while (t < 0.35f) { a.step(0.7f, 0f, 1f / 60f, 5000L, true); t += 1f / 60f }
        assertEquals("quiet within a third of a second", 0f, a.buzz, 0.01f)
        // Hovering out in front of her and moved, he does nothing either.
        val b = PenisArousal()
        val (buzz, came) = thrust(b, 6f, 1.5f, -0.5f, -0.3f)
        assertTrue(buzz.all { it == 0f })
        assertEquals(-1L, came)
    }

    @Test
    fun theComePulsesAreTwoOrThreeShortStrongOnes() {
        for ((timings, amps) in listOf(
            PenisArousal.COME_PULSE_TIMINGS_2 to PenisArousal.COME_PULSE_AMPS_2,
            PenisArousal.COME_PULSE_TIMINGS_3 to PenisArousal.COME_PULSE_AMPS_3
        )) {
            assertEquals(timings.size, amps.size)
            val pulses = amps.indices.filter { amps[it] > 0 }
            assertTrue(pulses.size in 2..3)
            pulses.forEach { assertTrue("short", timings[it] in 60L..160L); assertTrue("strong", amps[it] >= 200) }
        }
    }

    @Test
    fun reachingAndPushingTheCervixMakesHerMoanNotTooOften() {
        val c = PenisCervixPress()
        val at = BlossomCanalToyBuilder.PENIS_CERVIX_INSERT
        assertNull(c.step(0.8f, 0.016f, 0L))
        assertNull(c.step(at - 0.01f, 0.016f, 16L))
        val first = c.step(at + 0.01f, 0.016f, 32L)
        assertTrue("reaching it: $first", first != null && first in 0.55f..1f)
        // Held there: nothing more.
        var now = 48L
        repeat(120) { assertNull(c.step(at + 0.01f, 0.016f, now)); now += 16L }
        // A firm push on into it, once the last has passed: another.
        var got: Float? = null
        var ins = at + 0.01f
        repeat(10) { ins += 0.012f; got = got ?: c.step(ins, 0.016f, now); now += 16L }
        assertTrue("a firm push: $got", got != null)
    }

    @Test
    fun herLegsMoveMoreTheMoreSheIsPenetrated() {
        fun activity(drive: Float, kickEvery: Int = 0): Float {
            val legs = BlossomInvoluntaryLegs(42L)
            var sum = 0f
            for (i in 0 until 60 * 30) {
                val kick = if (kickEvery > 0 && i % kickEvery == 0) 1f else 0f
                val o = legs.step(1f / 60f, drive, kick)
                sum += abs(o[0]) + abs(o[1])
            }
            return sum / (60 * 30)
        }
        val none = activity(0f)
        val light = activity(0.2f)
        val deep = activity(1f)
        assertEquals("still with nothing in her", 0f, none, 1e-6f)
        assertTrue("a little when lightly: $light", light > 0f)
        assertTrue("more when deep: $deep > $light", deep > light * 2f)
        assertTrue("subtle: $deep", deep < 0.05f)
        assertTrue("a cervix push makes them jerk", activity(0.5f, kickEvery = 120) > activity(0.5f))
        // Never large.
        val legs = BlossomInvoluntaryLegs(7L)
        repeat(3000) { i -> val o = legs.step(1f / 60f, 1f, if (i % 90 == 0) 1f else 0f); assertTrue(abs(o[0]) < 0.15f && abs(o[1]) < 0.15f) }
        sin(0f)
    }

    @Test
    fun tenQuickTapsMakeHimComeButSlowOnesDoNot() {
        val t = com.example.ui.components.PenisTapTrigger()
        var now = 1_000L
        val quick = (1..10).map { now += 300; t.onTap(now) }
        org.junit.Assert.assertEquals(listOf(false, false, false, false, false, false, false, false, false, true), quick)
        // A pause longer than the gap starts the count again.
        repeat(9) { now += 300; t.onTap(now) }
        now += 2_000
        org.junit.Assert.assertFalse(t.onTap(now))
        org.junit.Assert.assertEquals(1, t.taps)
    }
}
// AI Studio sync refresh 2026-12-22
