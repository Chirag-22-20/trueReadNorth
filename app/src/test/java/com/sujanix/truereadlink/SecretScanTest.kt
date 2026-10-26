package com.sujanix.truereadlink

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fails the build if anything shaped like an AWS key is written in the app's code or resources.
 * Keys belong in local.properties (git-ignored) and reach the code only through BuildConfig.
 */
class SecretScanTest {

    private val accessKeyId = Regex("""\b(AKIA|ASIA)[0-9A-Z]{16}\b""")
    private val secretInCode = Regex("BasicAWSCredentials\\(\\s*\"")
    private val secretLiteral = Regex("""(?i)(secret|aws).{0,30}["'][A-Za-z0-9/+]{40}["']""")

    @Test
    fun noAwsKeysInSource() {
        val roots = listOf(File("src/main"), File("src/debug"), File("src/release"), File("build.gradle"))
        val findings = mutableListOf<String>()
        roots.filter { it.exists() }.forEach { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "java", "xml", "json", "gradle", "properties", "txt") }
                .forEach { file ->
                    file.readLines().forEachIndexed { i, line ->
                        if (accessKeyId.containsMatchIn(line) || secretInCode.containsMatchIn(line) || secretLiteral.containsMatchIn(line)) {
                            findings += "${file.path}:${i + 1}" // never print the line itself
                        }
                    }
                }
        }
        assertTrue("AWS key material written in source (move it to local.properties): $findings", findings.isEmpty())
    }

    /** Keys reach the code only through BuildConfig; no log line may print them. */
    @Test
    fun awsKeysAreNeverLogged() {
        val logOfKey = Regex("""Log\.[a-z]\(.*BuildConfig\.AWS_""")
        val findings = File("src/main").walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (logOfKey.containsMatchIn(line)) "${f.path}:${i + 1}" else null } }
            .toList()
        assertTrue("AWS key printed to the log: $findings", findings.isEmpty())
    }
}
