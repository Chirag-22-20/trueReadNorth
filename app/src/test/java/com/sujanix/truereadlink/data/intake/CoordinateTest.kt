package com.sujanix.truereadlink.data.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** latitude / longitude go to DynamoDB with exactly 6 decimals, cut (not rounded). */
class CoordinateTest {

    private val builder = IntakeRecordBuilder(IntakeTestSupport.rules)

    @Test fun longGpsValueIsCutTo6Decimals() {
        assertEquals("25.594095", builder.coordinate("25.59409587654321"))
        assertEquals("85.137566", builder.coordinate("85.1375669999"))
    }

    @Test fun cutNotRounded() = assertEquals("25.594095", builder.coordinate("25.5940959"))

    @Test fun shortValueIsPaddedTo6Decimals() {
        assertEquals("25.500000", builder.coordinate("25.5"))
        assertEquals("85.000000", builder.coordinate("85"))
    }

    @Test fun exactly6DecimalsUnchanged() = assertEquals("25.594095", builder.coordinate(" 25.594095 "))

    @Test fun negativeValue() = assertEquals("-12.345678", builder.coordinate("-12.3456789"))

    @Test fun emptyOrSentinelIsNull() {
        assertNull(builder.coordinate(""))
        assertNull(builder.coordinate(null))
        assertNull(builder.coordinate("null"))
    }

    @Test fun notANumberIsKeptForTheValidator() = assertEquals("abc", builder.coordinate("abc"))
}
