package com.sujanix.truereadlink.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviousReadingDataTest {
    @Test
    fun missingJsonReturnsEmptyReadings() {
        assertEquals(PreviousReadingData(), parsePreviousReadingData(null))
        assertEquals(PreviousReadingData(), parsePreviousReadingData("  "))
    }

    @Test
    fun malformedOrNonObjectJsonReturnsEmptyReadings() {
        assertEquals(PreviousReadingData(), parsePreviousReadingData("{"))
        assertEquals(PreviousReadingData(), parsePreviousReadingData("[]"))
    }

    @Test
    fun absentAndNullFieldsUseEmptyStrings() {
        assertEquals(
            PreviousReadingData(KWH = "123.4"),
            parsePreviousReadingData("""{"KWH":"123.4","KVAH":null}""")
        )
    }

    @Test
    fun allPreviousReadingFieldsAreParsed() {
        assertEquals(
            PreviousReadingData("9", "0.98", "123.4", "130.0", "10", "11"),
            parsePreviousReadingData(
                """{"Max_Demand":"9","PF":"0.98","KWH":"123.4","KVAH":"130.0","eKwh":"10","eKvah":"11"}"""
            )
        )
    }
}
