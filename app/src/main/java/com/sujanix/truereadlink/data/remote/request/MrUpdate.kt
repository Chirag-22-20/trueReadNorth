package com.sujanix.truereadlink.data.remote.request

data class MrUpdate(
    val mr_id: List<MrId>,
    val version: String
)