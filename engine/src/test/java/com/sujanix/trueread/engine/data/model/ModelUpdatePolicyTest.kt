package com.sujanix.trueread.engine.data.model

import com.sujanix.trueread.engine.data.model.ModelUpdatePolicy.Decision
import com.sujanix.trueread.engine.data.model.ModelUpdatePolicy.Failures
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelUpdatePolicyTest {

    private val now = 1_800_000_000_000L
    private val hour = 60L * 60L * 1000L
    private val none = Failures()

    private val v1 = StaticModelManifestProvider().modelItems.first { it.modelId == "spoof_clf" }
    private val v2 = v1.copy(version = 2, sha256 = "a".repeat(64), size = 123L)
    private val installedV1 = InstalledModelStore.Installed(1, v1.sha256, v1.size)
    private val installedV2 = InstalledModelStore.Installed(2, v2.sha256, v2.size)

    private fun decide(target: ModelManifestItem, installed: InstalledModelStore.Installed?, fileValid: Boolean = true, failures: Failures = none) =
        ModelUpdatePolicy.decide(target, installed, fileValid, failures, now)

    @Test fun sameVersionInstalled_isKept() = assertEquals(Decision.KEEP, decide(v1, installedV1))

    @Test fun higherPublishedVersion_isDownloaded() = assertEquals(Decision.DOWNLOAD, decide(v2, installedV1))

    @Test fun afterUpdate_sameVersionIsNotDownloadedAgain() = assertEquals(Decision.KEEP, decide(v2, installedV2))

    @Test fun lowerPublishedVersion_neverDowngrades() = assertEquals(Decision.KEEP, decide(v1, installedV2))

    @Test fun missingFile_isDownloadedEvenAtSameVersion() =
        assertEquals(Decision.DOWNLOAD, decide(v1, installedV1, fileValid = false))

    @Test fun nothingInstalled_isDownloaded() = assertEquals(Decision.DOWNLOAD, decide(v1, null, fileValid = false))

    @Test fun fewerMismatchesThanLimit_retriesNow() =
        assertEquals(Decision.DOWNLOAD, decide(v2, installedV1, failures = Failures(2, now - hour)))

    @Test fun repeatedMismatches_waitInsteadOfRedownloading() =
        assertEquals(Decision.WAIT, decide(v2, installedV1, failures = Failures(3, now - hour)))

    @Test fun repeatedMismatches_retryAfterADay() =
        assertEquals(Decision.DOWNLOAD, decide(v2, installedV1, failures = Failures(3, now - 25 * hour)))

    @Test fun fileThatFailedToLoad_staysBlocked() =
        assertEquals(Decision.WAIT, decide(v2, installedV1, failures = Failures(1, ModelUpdatePolicy.PERMANENT)))

    @Test fun waitingNeverAffectsAnAlreadyCurrentModel() =
        assertEquals(Decision.KEEP, decide(v2, installedV2, failures = Failures(3, now)))
}
