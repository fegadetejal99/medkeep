package com.medkeep.app.ui.dialogs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentPreviewHelperTest {

    @Test
    fun resolvePathsPrefersMultiPageCsvAndFallsBackToSingle() {
        assertEquals(
            listOf("/a.jpg", "/b.jpg"),
            DocumentPreviewHelper.resolvePaths("/a.jpg|/b.jpg|", "/fallback.jpg")
        )
        assertEquals(
            listOf("/single.pdf"),
            DocumentPreviewHelper.resolvePaths("", "/single.pdf")
        )
        assertTrue(DocumentPreviewHelper.resolvePaths("", "").isEmpty())
    }

    @Test
    fun detectKindHandlesCaseAndDisplayNameFallback() {
        assertEquals(PreviewKind.PDF, DocumentPreviewHelper.detectKind("/doc/RX.PDF"))
        assertEquals(PreviewKind.IMAGE, DocumentPreviewHelper.detectKind("/doc/scan.JPEG"))
        assertEquals(PreviewKind.PDF, DocumentPreviewHelper.detectKind("/doc/file", "report.pdf"))
        assertEquals(PreviewKind.UNKNOWN, DocumentPreviewHelper.detectKind("/doc/data.bin"))
    }

    @Test
    fun calculateInSampleSizeKeepsDecodedImageWithinLimit() {
        assertEquals(1, DocumentPreviewHelper.calculateInSampleSize(1200, 1600, 2048))
        assertEquals(2, DocumentPreviewHelper.calculateInSampleSize(4000, 3000, 2048))
        assertEquals(4, DocumentPreviewHelper.calculateInSampleSize(8000, 6000, 2048))
    }
}
