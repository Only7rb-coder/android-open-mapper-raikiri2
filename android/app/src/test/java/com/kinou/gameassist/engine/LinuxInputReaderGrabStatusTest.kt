package com.kinou.gameassist.engine

import org.junit.Assert.*
import org.junit.Test

/** Unit tests for EVIOCGRAB status parsing (pure, Android-framework independent). */
class LinuxInputReaderGrabStatusTest {

    @Test
    fun testParseGrabLine_Grabbed() {
        assertEquals(
            LinuxInputReader.ExclusiveGrabStatus.GRABBED,
            LinuxInputReader.parseGrabLine("EVIOCGRAB ok")
        )
        assertEquals(
            LinuxInputReader.ExclusiveGrabStatus.GRABBED,
            LinuxInputReader.parseGrabLine("exclusive /dev/input/event4: EVIOCGRAB ok")
        )
        assertEquals(
            LinuxInputReader.ExclusiveGrabStatus.GRABBED,
            LinuxInputReader.parseGrabLine("EVIOCGRAB OK")
        )
    }

    @Test
    fun testParseGrabLine_Failed() {
        assertEquals(
            LinuxInputReader.ExclusiveGrabStatus.FAILED,
            LinuxInputReader.parseGrabLine("EVIOCGRAB failed: Permission denied")
        )
        assertEquals(
            LinuxInputReader.ExclusiveGrabStatus.FAILED,
            LinuxInputReader.parseGrabLine("exclusive /dev/input/event4: EVIOCGRAB failed: EBUSY")
        )
        assertEquals(
            LinuxInputReader.ExclusiveGrabStatus.FAILED,
            LinuxInputReader.parseGrabLine("EVIOCGRAB FAILED")
        )
    }

    @Test
    fun testParseGrabLine_NeutralLinesReturnNull() {
        assertNull(LinuxInputReader.parseGrabLine("some other log line"))
        assertNull(LinuxInputReader.parseGrabLine(""))
        assertNull(LinuxInputReader.parseGrabLine("EVIOCGRAB"))
        assertNull(LinuxInputReader.parseGrabLine("ok"))
    }
}
