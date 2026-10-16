package com.sujanix.truereadlink.service

import java.math.BigDecimal

/** Parsed five-field response returned by the ONNX Engine. */
data class EngineReadingResponse(
    val reading: String,
    val meterType: String,
    val spoof: Boolean,
    val parameter: String,
    val ocrConfidence: Float
) {
    val hasReading: Boolean
        get() = reading.isNotBlank() && reading != "NA" &&
            runCatching { BigDecimal(reading) }.isSuccess

    fun isUsable(): Boolean = hasReading

    companion object {
        fun parse(raw: String): EngineReadingResponse? {
            val fields = raw.split('|')
            val reading = fields.getOrNull(0)?.trim().orEmpty()
            if (fields.size != 5 || reading.isBlank()) return null
            if (reading.equals("NA", ignoreCase = true) ||
                reading.startsWith("ERROR", ignoreCase = true)
            ) return null
            if (runCatching { BigDecimal(reading) }.isFailure) return null
            val confidence = fields[4].toFloatOrNull() ?: return null
            val meterType = fields[1].lowercase()
            val parameter = fields[3].lowercase()
            if (meterType !in setOf("analog", "digital", "unknown")) return null
            if (parameter !in setOf("kwh", "md", "pf", "kvah")) return null
            if (!confidence.isFinite() || confidence !in 0f..1f) return null

            return EngineReadingResponse(
                reading = fields[0],
                meterType = meterType,
                spoof = fields[2].toBooleanStrictOrNull() ?: return null,
                parameter = parameter,
                ocrConfidence = confidence.coerceIn(0f, 1f)
            )
        }
    }
}
