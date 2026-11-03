package com.sujanix.trueread.engine.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelManifestParserTest {

    private val defaults = ModelManifest(
        manifestVersion = 1,
        modelSetId = "trueread",
        modelSetVersion = 2,
        models = StaticModelManifestProvider().modelItems
    )

    private fun entry(id: String, version: Int, sha: String, size: Long, url: String = "https://example.com/$id") =
        """{"modelId":"$id","version":$version,"downloadUrl":"$url","size":$size,"sha256":"$sha"}"""

    private fun fullManifest(override: String? = null, overrideId: String? = null): String {
        val entries = defaults.models.map {
            if (it.modelId == overrideId && override != null) override
            else entry(it.modelId, it.version, it.sha256, it.size)
        }
        return """{"modelSetVersion":3,"models":[${entries.joinToString(",")}]}"""
    }

    @Test fun missingOrGarbageJson_returnsNull() {
        assertNull(ModelManifestParser.parse(null, defaults))
        assertNull(ModelManifestParser.parse("", defaults))
        assertNull(ModelManifestParser.parse("not json", defaults))
    }

    @Test fun firebaseValuesReplaceBuiltInSizeAndHash() {
        val newSha = "B".repeat(64)
        val json = fullManifest(entry("spoof_clf", 2, newSha, 999L), "spoof_clf")
        val manifest = ModelManifestParser.parse(json, defaults)!!.manifest
        val spoof = manifest.models.first { it.modelId == "spoof_clf" }
        assertEquals(2, spoof.version)
        assertEquals(999L, spoof.size)
        assertEquals(newSha.lowercase(), spoof.sha256) // stored lowercase
        assertEquals("spoof_clf.int8.onnx", spoof.fileName) // file name stays fixed in the app
        assertEquals(3, manifest.modelSetVersion)
        assertEquals(12, manifest.models.size)
    }

    @Test fun invalidEntryFallsBackForThatModelOnly() {
        val badSha = entry("dial-obb", 5, "not-a-hash", 10L)
        val result = ModelManifestParser.parse(fullManifest(badSha, "dial-obb"), defaults)!!
        val dial = result.manifest.models.first { it.modelId == "dial-obb" }
        assertEquals(1, dial.version) // built-in default kept
        assertTrue(result.warnings.any { it.startsWith("dial-obb") })
        assertEquals(12, result.manifest.models.size)
    }

    @Test fun httpUrlIsRejected() {
        val http = entry("meter_presence", 2, "c".repeat(64), 10L, url = "http://insecure/x")
        val result = ModelManifestParser.parse(fullManifest(http, "meter_presence"), defaults)!!
        assertEquals(1, result.manifest.models.first { it.modelId == "meter_presence" }.version)
    }

    @Test fun missingModelUsesDefaultAndUnknownModelIsIgnored() {
        val json = """{"models":[${entry("svtrv2-long", 4, "d".repeat(64), 7L)},${entry("new-model", 1, "e".repeat(64), 7L)}]}"""
        val result = ModelManifestParser.parse(json, defaults)!!
        assertEquals(4, result.manifest.models.first { it.modelId == "svtrv2-long" }.version)
        assertEquals(1, result.manifest.models.first { it.modelId == "spoof_clf" }.version)
        assertTrue(result.manifest.models.none { it.modelId == "new-model" })
        assertTrue(result.warnings.any { it.contains("new-model") })
    }

    /** The JSON checked into the repo for Firebase must parse cleanly with no warnings. */
    @Test fun repositoryManifestFileIsValid() {
        val file = listOf("../firebase-model-manifest.json", "firebase-model-manifest.json").map(::File).first { it.isFile }
        val result = ModelManifestParser.parse(file.readText(), defaults)!!
        assertTrue("warnings: ${result.warnings}", result.warnings.isEmpty())
        defaults.models.forEach { d ->
            val m = result.manifest.models.first { it.modelId == d.modelId }
            assertEquals(d.sha256.lowercase(), m.sha256)
            assertEquals(d.size, m.size)
        }
    }
}
