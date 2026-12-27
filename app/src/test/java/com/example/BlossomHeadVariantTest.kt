package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.HeadFlags
import com.example.ui.components.HeadVariant
import com.example.ui.components.toFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomHeadVariantTest {
    @Test fun refinedMapsToV84() = assertEquals(HeadFlags(true, true, false), HeadVariant.V84_REFINED.toFlags())
    @Test fun originalMapsToV84PlusOriginal() = assertEquals(HeadFlags(true, true, true), HeadVariant.V84_ORIGINAL.toFlags())
    @Test fun v83MapsToV83Only() = assertEquals(HeadFlags(false, true, false), HeadVariant.V83.toFlags())

    @Test fun makeHumanMapsToV84PlusMakeHuman() {
        assertTrue(HeadVariant.MAKEHUMAN.available)
        assertEquals(HeadFlags(true, true, false, true), HeadVariant.MAKEHUMAN.toFlags())
    }

    @Test fun defaultIsRefinedAndMatchesTodaysFlags() {
        val s = BlossomViewportSessionState()
        assertEquals(HeadVariant.V84_REFINED, s.headVariant)
        assertTrue(s.betaV84CraniofacialSdf); assertTrue(s.betaV83AnatomicalFaceSculpt); assertFalse(s.betaV84Original)
    }

    @Test fun selectingOriginalSetsFlags() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V84_ORIGINAL)
        assertTrue(s.betaV84CraniofacialSdf); assertTrue(s.betaV84Original)
        assertEquals(HeadVariant.V84_ORIGINAL, s.headVariant)
    }

    @Test fun selectingV83ClearsV84AndOriginal() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V84_ORIGINAL); s.selectHeadVariant(HeadVariant.V83)
        assertFalse(s.betaV84CraniofacialSdf); assertFalse(s.betaV84Original); assertTrue(s.betaV83AnatomicalFaceSculpt)
        assertEquals(HeadVariant.V83, s.headVariant)
    }

    @Test fun selectingMakeHumanSetsFlag() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V83); s.selectHeadVariant(HeadVariant.MAKEHUMAN)
        assertTrue(s.betaMakeHumanHead); assertTrue(s.betaV84CraniofacialSdf); assertFalse(s.betaV84Original)
        assertEquals(HeadVariant.MAKEHUMAN, s.headVariant)
    }

    @Test fun selectingRefinedClearsMakeHuman() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.MAKEHUMAN); s.selectHeadVariant(HeadVariant.V84_REFINED)
        assertFalse(s.betaMakeHumanHead); assertEquals(HeadVariant.V84_REFINED, s.headVariant)
    }

    @Test fun resetAllBetasClearsMakeHuman() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.MAKEHUMAN); s.disableAllBetaToggles()
        assertFalse(s.betaMakeHumanHead); assertEquals(HeadVariant.LEGACY, s.headVariant)
    }

    @Test fun legacyMapsToNoHeadBetas() = assertEquals(HeadFlags(false, false, false), HeadVariant.LEGACY.toFlags())

    @Test fun resetAllBetasSelectsLegacyAndClearsOriginal() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V84_ORIGINAL); s.disableAllBetaToggles()
        assertEquals(HeadVariant.LEGACY, s.headVariant); assertFalse(s.betaV84Original); assertFalse(s.betaV84CraniofacialSdf)
    }

    @Test fun selectingLegacyClearsAllHeadBetasAndBackToRefinedRestores() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.LEGACY)
        assertFalse(s.betaV84CraniofacialSdf); assertFalse(s.betaV83AnatomicalFaceSculpt); assertFalse(s.betaV84Original)
        assertEquals(HeadVariant.LEGACY, s.headVariant)
        s.selectHeadVariant(HeadVariant.V84_REFINED)
        assertEquals(HeadVariant.V84_REFINED.toFlags(), HeadFlags(s.betaV84CraniofacialSdf, s.betaV83AnatomicalFaceSculpt, s.betaV84Original))
    }

    @Test fun refinedBaselineMapsToRecoverableV84BaselineFlag() {
        assertTrue(HeadVariant.V84_REFINED_BASELINE.available)
        assertEquals(
            HeadFlags(v84 = true, v83 = true, v84Original = false, makeHuman = false, v84RefinedBaseline = true),
            HeadVariant.V84_REFINED_BASELINE.toFlags()
        )
        val s = BlossomViewportSessionState()
        s.selectHeadVariant(HeadVariant.V84_REFINED_BASELINE)
        assertEquals(HeadVariant.V84_REFINED_BASELINE, s.headVariant)
        assertTrue(s.betaV84CraniofacialSdf)
        assertTrue(s.betaV84RefinedBaseline)
        assertFalse(s.betaV84Original)
        assertFalse(s.betaMakeHumanHead)
        s.selectHeadVariant(HeadVariant.V84_REFINED)
        assertEquals(HeadVariant.V84_REFINED, s.headVariant)
        assertFalse(s.betaV84RefinedBaseline)
    }
}
// AI Studio sync refresh 2026-12-22
