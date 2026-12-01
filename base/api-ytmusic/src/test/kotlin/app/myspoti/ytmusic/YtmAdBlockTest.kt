package app.myspoti.ytmusic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.util.concurrent.TimeUnit

class YtmAdBlockTest {
    private fun scenario(name: String) {
        val node = System.getProperty("myspoti.node")?.takeIf { it.isNotBlank() } ?: "node"
        val available = runCatching {
            val p = ProcessBuilder(node, "--version").start()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)
        assumeTrue(available, "Node is not installed")
        val script = File.createTempFile("ytm-adblock", ".js").apply { writeText(YtmAdBlock.SCRIPT) }
        val harness = File.createTempFile("ytm-adblock-harness", ".js").apply {
            writeText(YtmAdBlockTest::class.java.getResourceAsStream("/node/ytm-adblock-harness.js")!!.bufferedReader().use { it.readText() })
        }
        try {
            val p = ProcessBuilder(node, harness.path, script.path, name).redirectErrorStream(true).start()
            assertTrue(p.waitFor(30, TimeUnit.SECONDS), "Node harness timed out")
            val out = p.inputStream.bufferedReader().readText()
            assertEquals(0, p.exitValue(), out)
            assertTrue(out.contains("\"ok\":true"), out)
        } finally { script.delete(); harness.delete() }
    }

    @Test fun `initial player responses and JSON parsing retain the song and reject ad fields`() = scenario("initial")
    @Test fun `fetch and XHR preserve their contracts while pruning player responses`() = scenario("network")
    @Test fun `sign in pages other sites and child frames remain untouched`() = scenario("scope")
}
