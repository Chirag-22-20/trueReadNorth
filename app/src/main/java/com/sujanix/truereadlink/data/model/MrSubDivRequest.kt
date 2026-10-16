package com.sujanix.truereadlink.data.model

data class MrSubDivRequest(
    val mr_id: String
)

data class MrSubdivResponse(
    val success: Boolean,
    val mr_id: Long,
    val ofc_subdivision: String?
)