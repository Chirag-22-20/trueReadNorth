package com.sujanix.truereadlink.data.intake

import java.math.BigDecimal

/**
 * Kotlin port of validate_app_payload.py, check for check and in the same order, so the phone
 * decides exactly what the backend's script decides. Each error also carries the contract's error
 * code, which picks what goes in TrueReadFailedSouth.
 *
 * Input is the plain record (String / Boolean / Number / Map / null values), as the script sees
 * it after unwrapping DynamoDB wire format. [typed] = true because the app always sends wire
 * format (numbers as S), which enables the script's "stored as the number" warning.
 *
 * SummaryCalculatorEquivalence-style parity: ContractParityTest runs the same fixtures through
 * this class and the Python script and requires the same errors and warnings, case by case.
 */
class PayloadValidator(private val rules: ContractRules) {

    data class Issue(val field: String, val code: String, val message: String)

    data class Result(val errors: List<Issue>, val warnings: List<Issue>) {
        val ok: Boolean get() = errors.isEmpty()
    }

    fun checkIntake(p: Map<String, Any?>, typed: Boolean = true): Result {
        val errors = mutableListOf<Issue>()
        val warnings = mutableListOf<Issue>()
        fun err(f: String, code: String, m: String) { errors += Issue(f, code, m) }
        fun warn(f: String, m: String) { warnings += Issue(f, "WARNING", m) }
        val fields = rules.fields

        // 1. unknown names
        for (k in p.keys) if (k !in fields) err(k, CAPTURE_CORRUPT, "not a field the consumer reads")

        // 2. required
        for ((name, spec) in fields) {
            if (!spec.isRequired) continue
            val v = p[name]
            if (v == null || (v is String && v.isBlank())) err(name, MISSING_FIELD, "REQUIRED and missing/blank")
        }

        // 3. sentinels sent as text
        for ((k, v) in p) {
            if (v is String && v.trim().lowercase() in rules.nullSentinels && v != "") {
                err(k, INVALID_READING, "'$v' is a null sentinel")
            }
        }

        // 4. literals the index depends on
        val status = p["status"]
        if (status != null && status != "PENDING") err("status", CAPTURE_CORRUPT, "must be exactly PENDING, got '$status'")
        val d = p["discom"]
        if (truthy(d) && d != "SBPDCL" && d != "NBPDCL") err("discom", UNKNOWN_DISCOM, "'$d' is not SBPDCL or NBPDCL")

        // 5. record_id shape
        val rid = p["record_id"]
        if (truthy(rid)) {
            val want = listOf("discom", "consumer_account_no", "section_code", "billing_month")
                .joinToString("#") { if (p.containsKey(it)) pyStr(p[it]) else "" }
            if (rid != want) err("record_id", CAPTURE_CORRUPT, "expected '$want', got '$rid'")
        }

        // 6. timestamps
        for (f in rules.timestampFields) {
            val v = p[f] ?: continue
            val s = pyStr(v)
            if (!ISO_TS.matches(s)) err(f, INVALID_DATE, "'$s' is not ISO 8601 with an offset")
            else if (s.endsWith("Z") || s.endsWith("+00:00")) warn(f, "is UTC")
        }

        // 7. dates
        for (f in rules.dateFields + listOf("billing_month", "reading_date")) {
            val v = p[f] ?: continue
            if (!ISO_DATE.matches(pyStr(v))) err(f, INVALID_DATE, "'${pyStr(v)}' must be YYYY-MM-DD")
        }
        val bm = p["billing_month"]
        if (truthy(bm) && ISO_DATE.matches(pyStr(bm)) && !pyStr(bm).endsWith("-01")) {
            err("billing_month", INVALID_DATE, "'${pyStr(bm)}' must be the first of the month")
        }

        // 8. derived keys agree with read_at
        val ra = p["read_at"]
        if (truthy(ra) && ISO_TS.matches(pyStr(ra))) {
            val raS = pyStr(ra)
            val rd = p["reading_date"]
            if (truthy(rd) && rd != raS.take(10)) err("reading_date", INVALID_DATE, "must be read_at[:10] = '${raS.take(10)}'")
            val pa = p["pending_at"]
            if (truthy(pa) && pa != ra) warn("pending_at", "normally identical to read_at")
            if (truthy(bm) && pyStr(bm).take(7) != raS.take(7)) err("billing_month", INVALID_DATE, "does not match read_at month")
        }

        // 9. numerics against the real column
        for ((f, limit) in rules.numericLimits) {
            if (!p.containsKey(f)) continue
            val raw = p[f] ?: continue
            val (prec, scale) = limit
            if (raw is Boolean) { err(f, INVALID_READING, "is a boolean but the column is numeric"); continue }
            val text = pyStr(raw)
            val dec = parseDecimal(text)
            if (dec == null) { err(f, INVALID_READING, "'$text' is not a number (numeric($prec,$scale))"); continue }
            if (dec.abs() >= BigDecimal.TEN.pow(prec - scale)) {
                err(f, VALUE_OUT_OF_RANGE, "'$text' does not fit numeric($prec,$scale)")
            }
            if (typed && raw is String && pyDecimalStr(text.trim()) != text.trim()) {
                warn(f, "'$text' is stored as the number ${pyDecimalStr(text.trim())}")
            }
        }

        // 10. text lengths
        for ((f, lim) in rules.textLimits) {
            val v = p[f]
            if (v is String && v.codePointCount(0, v.length) > lim) err(f, FIELD_TOO_LONG, "${v.length} chars exceeds $lim")
        }

        // 11. booleans
        val spoof = p["is_spoofed"]
        if (spoof != null && spoof !is Boolean) err("is_spoofed", CAPTURE_CORRUPT, "must be a DynamoDB BOOL")

        // 12. image keys
        for (f in rules.imageKeyFields) {
            val v = p[f]
            if (v is String && (v.startsWith("\"") || v.endsWith("\""))) err(f, CAPTURE_CORRUPT, "has surrounding double quotes")
        }

        // 13. legal but costly later
        if (!p.containsKey("raw_record")) warn("raw_record", "absent")
        if (!p.containsKey("office")) warn("office", "absent")
        if (!truthy(p["agency_code"])) warn("agency_code", "absent")

        return Result(errors, warnings)
    }

    /** check_failed of the script, for the failed-table item. */
    fun checkFailed(p: Map<String, Any?>): Result {
        val errors = mutableListOf<Issue>()
        val warnings = mutableListOf<Issue>()
        val spec = rules.failedFields
        for (k in p.keys) if (k !in spec) warnings += Issue(k, "WARNING", "not a field the tooling reads")
        for ((name, s) in spec) if (s.isRequired && !truthy(p[name])) errors += Issue(name, CAPTURE_CORRUPT, "REQUIRED on a failed item and missing")
        if (p.containsKey("status") || p.containsKey("pending_at")) errors += Issue("status", CAPTURE_CORRUPT, "failed item must not carry status/pending_at")
        val rid = p["record_id"]
        if (truthy(rid) && !FAILED_ID.matches(pyStr(rid))) errors += Issue("record_id", CAPTURE_CORRUPT, "must be FAILED#<24 hex>")
        val fa = p["failed_at"]; val fd = p["failed_date"]
        if (truthy(fa) && truthy(fd) && fd != pyStr(fa).take(10)) errors += Issue("failed_date", CAPTURE_CORRUPT, "must be failed_at[:10]")
        val code = p["error_code"]
        if (truthy(code) && !ERROR_CODE.matches(pyStr(code))) errors += Issue("error_code", CAPTURE_CORRUPT, "should be SCREAMING_SNAKE_CASE")
        return Result(errors, warnings)
    }

    /**
     * App-side rule on top of the script: this build writes only to the NORTH tables, so anything
     * that is not NBPDCL goes to TrueReadFailedNorth (the contract's convention for UNKNOWN_DISCOM).
     */
    fun checkNorthOnly(p: Map<String, Any?>): Issue? {
        val d = p["discom"]
        return if (d == NORTH_DISCOM || d == null) null
        else Issue("discom", UNKNOWN_DISCOM, "'$d' is not $NORTH_DISCOM; this build writes only to the North tables")
    }

    companion object {
        const val NORTH_DISCOM = "NBPDCL"

        const val CAPTURE_CORRUPT = "CAPTURE_CORRUPT"
        const val MISSING_FIELD = "MISSING_FIELD"
        const val INVALID_READING = "INVALID_READING"
        const val UNKNOWN_DISCOM = "UNKNOWN_DISCOM"
        const val INVALID_DATE = "INVALID_DATE"
        const val VALUE_OUT_OF_RANGE = "VALUE_OUT_OF_RANGE"
        const val FIELD_TOO_LONG = "FIELD_TOO_LONG"
        const val AWS_WRITE_FAILED = "AWS_WRITE_FAILED"
        /** The intake API refused the body with a 4xx (not a network or server problem). */
        const val API_REJECTED = "API_REJECTED"
        const val ITEM_TOO_LARGE = "ITEM_TOO_LARGE"

        private val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
        private val ISO_TS = Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?([+-]\d{2}:\d{2}|Z)""")
        private val FAILED_ID = Regex("""FAILED#[0-9a-f]{24}""")
        private val ERROR_CODE = Regex("""[A-Z][A-Z0-9_]*""")
        private val PLAIN_DECIMAL = Regex("""([+-]?)(\d*)(?:\.(\d*))?""")

        /** Python truthiness for the value types a record holds. */
        fun truthy(v: Any?): Boolean = when (v) {
            null -> false
            is String -> v.isNotEmpty()
            is Boolean -> v
            is Map<*, *> -> v.isNotEmpty()
            is Collection<*> -> v.isNotEmpty()
            is BigDecimal -> v.signum() != 0
            is Number -> v.toDouble() != 0.0
            else -> true
        }

        /** Python str() for the value types a record holds. */
        fun pyStr(v: Any?): String = when (v) {
            null -> "None"
            is Boolean -> if (v) "True" else "False"
            is BigDecimal -> v.toPlainString()
            else -> v.toString()
        }

        /** Decimal(str(raw)): Python allows surrounding whitespace; null when not a number. */
        fun parseDecimal(text: String): BigDecimal? {
            val t = text.trim()
            if (t.isEmpty() || t.contains('_')) return null
            return runCatching { BigDecimal(t) }.getOrNull()
        }

        /** str(Decimal(s)) for plain decimal text ("09759" -> "9759", ".5" -> "0.5", "+5" -> "5"). */
        fun pyDecimalStr(s: String): String {
            val m = PLAIN_DECIMAL.matchEntire(s)
            if (m == null || (m.groupValues[2].isEmpty() && m.groupValues[3].isEmpty())) {
                return parseDecimal(s)?.toString() ?: s
            }
            val sign = if (m.groupValues[1] == "-") "-" else ""
            val intPart = m.groupValues[2].trimStart('0').ifEmpty { "0" }
            val frac = m.groupValues[3]
            return if (frac.isEmpty()) "$sign$intPart" else "$sign$intPart.$frac"
        }
    }
}
