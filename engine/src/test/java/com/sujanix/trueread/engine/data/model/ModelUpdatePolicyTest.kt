package com.sujanix.trueread.engine.data.model

import com.sujanix.trueread.engine.data.model.ModelUpdatePolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelUpdatePolicyTest {

    private val v1 = StaticModelManifestProvider().modelItems.first { it.modelId == "spoof_clf" }
    private val v2 = v1.copy(version = 2, sha256 = "a".repeat(64), size = 123L)
    private val installedV1 = InstalledModelStore.Installed(1, v1.sha256, v1.size)
    private val installedV2 = InstalledModelStore.Installed(2, v2.sha256, v2.size)

    @Test fun sameVersionInstalled_isKept() =
        assertEquals(Decision.KEEP, ModelUpdatePolicy.decide(v1, installedV1, localFileValid = true, verificationFailures = 0))

    @Test fun higherPublishedVersion_isDownloaded() =
        assertEquals(Decision.DOWNLOAD, ModelUpdatePolicy.decide(v2, installedV1, true, 0))

    @Test fun afterUpdate_sameVersionIsNotDownloadedAgain() =
        assertEquals(Decision.KEEP, ModelUpdatePolicy.decide(v2, installedV2, true, 0))

    @Test fun lowerPublishedVersion_neverDowngrades() =
        assertEquals(Decision.KEEP, ModelUpdatePolicy.decide(v1, installedV2, true, 0))

    @Test fun missingFile_isDownloadedEvenAtSameVersion() =
        assertEquals(Decision.DOWNLOAD, ModelUpdatePolicy.decide(v1, installedV1, localFileValid = false, verificationFailures = 0))

    @Test fun nothingInstalled_isDownloaded() =
        assertEquals(Decision.DOWNLOAD, ModelUpdatePolicy.decide(v1, null, false, 0))

    @Test fun repeatedlyFailingPublishedFile_isBlocked() =
        assertEquals(
            Decision.BLOCKED,
            ModelUpdatePolicy.decide(v2, installedV1, true, ModelUpdatePolicy.MAX_VERIFICATION_FAILURES)
        )

    @Test fun fewerFailuresThanLimit_stillRetries() =
        assertEquals(
            Decision.DOWNLOAD,
            ModelUpdatePolicy.decide(v2, installedV1, true, ModelUpdatePolicy.MAX_VERIFICATION_FAILURES - 1)
        )
}
