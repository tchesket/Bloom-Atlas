package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.HeadFlags
import com.example.ui.components.HeadVariant
import com.example.ui.components.toFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlossomHeadVariantTest {
    @Test fun refinedMapsToV84() = assertEquals(HeadFlags(true, true, false), HeadVariant.V84_REFINED.toFlags())
    @Test fun originalMapsToV84PlusOriginal() = assertEquals(HeadFlags(true, true, true), HeadVariant.V84_ORIGINAL.toFlags())
    @Test fun v83MapsToV83Only() = assertEquals(HeadFlags(false, true, false), HeadVariant.V83.toFlags())

    @Test fun unavailableMakeHumanFallsBackToRefined() {
        assertFalse(HeadVariant.MAKEHUMAN.available)
        assertEquals(HeadVariant.V84_REFINED.toFlags(), HeadVariant.MAKEHUMAN.toFlags())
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

    @Test fun selectingMakeHumanWhileUnavailableGivesRefined() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V83); s.selectHeadVariant(HeadVariant.MAKEHUMAN)
        assertEquals(HeadVariant.V84_REFINED, s.headVariant)
    }

    @Test fun resetAllBetasLeavesNoHeadSelectedAndClearsOriginal() {
        val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V84_ORIGINAL); s.disableAllBetaToggles()
        assertNull(s.headVariant); assertFalse(s.betaV84Original); assertFalse(s.betaV84CraniofacialSdf)
    }
}
