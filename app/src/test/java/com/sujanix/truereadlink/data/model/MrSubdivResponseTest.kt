package com.sujanix.truereadlink.data.model

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** get_mr_subdiv answers: seen on 26 Oct with mr_id "MRCTEST", which a Long field could not read. */
class MrSubdivResponseTest {

    private val gson = Gson()

    @Test
    fun textReaderIdIsRead() {
        val r = gson.fromJson("""{"success":true,"mr_id":"MRCTEST","ofc_subdivision":"DAUD"}""", MrSubdivResponse::class.java)
        assertTrue(r.success)
        assertEquals("MRCTEST", r.mr_id)
        assertEquals("DAUD", r.ofc_subdivision)
    }

    @Test
    fun numericReaderIdIsStillRead() {
        val r = gson.fromJson("""{"success":true,"mr_id":123,"ofc_subdivision":"KOILWAR"}""", MrSubdivResponse::class.java)
        assertEquals("123", r.mr_id)
        assertEquals("KOILWAR", r.ofc_subdivision)
    }
}
