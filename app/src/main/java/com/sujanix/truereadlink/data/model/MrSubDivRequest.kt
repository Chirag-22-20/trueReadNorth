package com.sujanix.truereadlink.data.model

data class MrSubDivRequest(
    val mr_id: String
)

data class MrSubdivResponse(
    val success: Boolean,
    /** The server sends text (e.g. "MRCTEST"); as Long the whole answer failed to parse. Not read anywhere. */
    val mr_id: String?,
    val ofc_subdivision: String?
)