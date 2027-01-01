package com.medkeep.app.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BpLcdReaderTest {

    @Test
    fun parsesSlashFormatWithPulse() {
        val result = BpLcdReader.parse("BP 126/82 mmHg  Pulse 74 bpm")
        assertNotNull(result)
        assertEquals(126, result!!.systolic)
        assertEquals(82, result.diastolic)
        assertEquals(74, result.pulse)
    }

    @Test
    fun parsesLabeledLcdLines() {
        val result = BpLcdReader.parse("SYS 142\nDIA 91\nPUL 68")
        assertNotNull(result)
        assertEquals(142, result!!.systolic)
        assertEquals(91, result.diastolic)
        assertEquals(68, result.pulse)
    }

    @Test
    fun parsesVerticalUnlabeledLcdNumbers() {
        val result = BpLcdReader.parse("118\n76\n70")
        assertNotNull(result)
        assertEquals(118, result!!.systolic)
        assertEquals(76, result.diastolic)
        assertEquals(70, result.pulse)
    }

    @Test
    fun rejectsEmptyOrNoiseText() {
        assertNull(BpLcdReader.parse(""))
        assertNull(BpLcdReader.parse("no numbers here"))
    }
}
