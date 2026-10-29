package com.sujanix.trueread.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** processReadingV3 = the V2 reading + which path read it, only when a reading was found. */
class ReadingSourceTest {

    @Test
    fun successfulReadingGetsItsSource() {
        assertEquals("6350|digital|false|kwh|0.9800|local",
            MeterProcessingRouter.withSource("6350|digital|false|kwh|0.9800", MeterProcessingRouter.SOURCE_LOCAL))
        assertEquals("6350|digital|false|kwh|0.0000|api",
            MeterProcessingRouter.withSource("6350|digital|false|kwh|0.0000", MeterProcessingRouter.SOURCE_API))
    }

    @Test
    fun errorsAreReturnedUnchanged() {
        assertEquals("ERROR|LOCAL_TIMEOUT", MeterProcessingRouter.withSource("ERROR|LOCAL_TIMEOUT", "local"))
        assertEquals("ERROR|API_NO_READING", MeterProcessingRouter.withSource("ERROR|API_NO_READING", "api"))
        assertEquals("NA|unknown|false|kwh|0.0000", MeterProcessingRouter.withSource("NA|unknown|false|kwh|0.0000", "local"))
    }
}
