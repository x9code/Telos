package site.hellodeepak.telos

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseFeedTest {
    private val digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val feed = """
        {"tag_name":"v0.10.0","draft":false,"prerelease":false,"assets":[
        {"name":"Telos.apk","size":3,"digest":"$digest",
        "browser_download_url":"https://github.com/x9code/Telos/releases/download/v0.10.0/Telos.apk"}]}
    """.trimIndent()

    @Test fun comparesNumericVersions() {
        val release = parseRelease(feed)
        assertTrue(release.newerThan("0.9.99"))
        assertFalse(release.newerThan("0.10.0"))
        assertFalse(release.newerThan("1.0.0"))
    }

    @Test fun onlyAcceptsOfficialStableAssets() {
        listOf(
            feed.replace("x9code", "other"),
            feed.replace("v0.10.0", "main"),
            feed.replace("false", "true"),
            feed.replace(digest, ""),
            feed.replace("Telos.apk", "unrelated.apk")
        ).forEach { assertTrue(runCatching { parseRelease(it) }.isFailure) }
    }

    @Test fun rejectsTruncationCorruptionAndExtraBytes() = runBlocking {
        val release = parseRelease(feed)
        release.verify("abc".byteInputStream())
        listOf("ab", "abd", "abcd").forEach { text ->
            assertTrue(runCatching { release.verify(text.byteInputStream()) }.isFailure)
        }
    }
}
