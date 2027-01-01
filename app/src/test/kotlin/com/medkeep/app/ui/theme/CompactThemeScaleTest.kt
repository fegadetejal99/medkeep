package com.medkeep.app.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class CompactThemeScaleTest {

    @Test
    fun compactScaleFactorsStayReadable() {
        assertTrue(COMPACT_DENSITY_SCALE in 0.88f..0.98f)
        assertTrue(COMPACT_FONT_SCALE >= 1.0f)
    }

    @Test
    fun compactDimensTightenSpacingAndPadding() {
        assertTrue(CompactDimens.screenPadH < StandardDimens.screenPadH)
        assertTrue(CompactDimens.sectionGap < StandardDimens.sectionGap)
        assertTrue(CompactDimens.cardPadV < StandardDimens.cardPadV)
        assertTrue(CompactDimens.iconBox < StandardDimens.iconBox)
        assertTrue(CompactDimens.buttonHeight < StandardDimens.buttonHeight)
    }
}
