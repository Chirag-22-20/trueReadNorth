package com.sujanix.trueread.engine.data.model

/**
 * Pure decision logic for one model (no Android, unit-tested).
 *
 * Rules:
 *  1. Missing or unreadable local file  -> download the published model.
 *  2. Published version > installed     -> download it.
 *  3. Published version <= installed    -> keep what is installed (no downgrades, no re-downloads).
 *  4. Download links are fixed and the file behind them is overwritten on release, so a phone
 *     can briefly receive bytes that don't match the manifest (file replaced before Firebase
 *     was updated, or mid-download). After [MAX_VERIFICATION_FAILURES] mismatches for the same
 *     (version, sha256) the model waits [RETRY_AFTER_MS] before trying again instead of
 *     re-downloading on every retry. Publishing a new version/hash retries immediately.
 *  5. A published file that downloaded fine but could not be *loaded* by the Engine is blocked
 *     permanently ([PERMANENT]) until a different version/hash is published.
 */
object ModelUpdatePolicy {
    const val MAX_VERIFICATION_FAILURES = 3
    const val RETRY_AFTER_MS = 24L * 60L * 60L * 1000L
    const val PERMANENT = Long.MAX_VALUE

    enum class Decision { KEEP, DOWNLOAD, WAIT }

    data class Failures(val count: Int = 0, val lastAtMs: Long = 0L)

    fun decide(
        target: ModelManifestItem,
        installed: InstalledModelStore.Installed?,
        localFileValid: Boolean,
        failures: Failures,
        nowMs: Long
    ): Decision {
        val needsDownload = !localFileValid || installed == null || target.version > installed.version
        if (!needsDownload) return Decision.KEEP
        if (failures.lastAtMs == PERMANENT) return Decision.WAIT
        if (failures.count >= MAX_VERIFICATION_FAILURES && nowMs - failures.lastAtMs < RETRY_AFTER_MS) {
            return Decision.WAIT
        }
        return Decision.DOWNLOAD
    }
}
