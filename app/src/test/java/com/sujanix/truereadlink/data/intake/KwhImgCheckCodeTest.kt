package com.sujanix.truereadlink.data.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** kwh_img_check_code: YES for an OK visit, NO for Door Locked / Meter Defective. */
class KwhImgCheckCodeTest {

    @Test fun okIsYes() {
        assertEquals("YES", IntakeRecordBuilder.kwhImgCheckCode("Ok"))
        assertEquals("YES", IntakeRecordBuilder.kwhImgCheckCode(" OK "))
    }

    @Test fun doorLockedIsNo() = assertEquals("NO", IntakeRecordBuilder.kwhImgCheckCode("Door Locked"))

    @Test fun meterDefectiveIsNo() = assertEquals("NO", IntakeRecordBuilder.kwhImgCheckCode("Meter Defective"))

    @Test fun otherOrEmptyIsNull() {
        assertNull(IntakeRecordBuilder.kwhImgCheckCode(""))
        assertNull(IntakeRecordBuilder.kwhImgCheckCode(null))
        assertNull(IntakeRecordBuilder.kwhImgCheckCode("Something else"))
    }
}
