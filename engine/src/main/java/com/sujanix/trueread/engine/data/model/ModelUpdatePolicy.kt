package com.sujanix.trueread.engine.data.model

/**
 * Pure decision logic for one model (no Android, unit-tested).
 *
 * Rules:
 *  1. Missing or unreadable local file  -> download the published model.
 *  2. Published version > installed     -> download it.
 *  3. Published version <= installed    -> keep what is installed (no downgrades, no re-downloads).
 *  4. A published (version, sha256) that has failed verification [MAX_VERIFICATION_FAILURES]
 *     times is BLOCKED until Firebase publishes a different version or hash; the installed
 *     model keeps working meanwhile.
 */
object ModelUpdatePolicy {
    const val MAX_VERIFICATION_FAILURES = 3

    enum class Decision { KEEP, DOWNLOAD, BLOCKED }

    fun decide(
        target: ModelManifestItem,
        installed: InstalledModelStore.Installed?,
        localFileValid: Boolean,
        verificationFailures: Int
    ): Decision {
        val needsDownload = !localFileValid || installed == null || target.version > installed.version
        if (!needsDownload) return Decision.KEEP
        return if (verificationFailures >= MAX_VERIFICATION_FAILURES) Decision.BLOCKED else Decision.DOWNLOAD
    }
}
