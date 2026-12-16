package site.hellodeepak.telos

import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val FEED = "https://api.github.com/repos/x9code/Telos/releases/latest"
private const val DOWNLOAD = "https://github.com/x9code/Telos/releases/download/"
private const val MAX_APK = 128L * 1024 * 1024
private const val TIMEOUT = 25000
private const val MAX_FEED = 512 * 1024
private val semver = Regex("""v(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")
private val checksum = Regex("sha256:[a-f0-9]{64}")
private val format = Json { ignoreUnknownKeys = true }

@Serializable
internal data class ReleaseFile(val tag: String, val digest: String, val size: Long) {
    val url get() = "$DOWNLOAD$tag/Telos.apk"

    fun newerThan(installed: String): Boolean {
        val next = semver.matchEntire(tag)?.destructured?.toList()
        val current = semver.matchEntire("v$installed")?.destructured?.toList()
        if (next == null || current == null) return false
        val difference = next.zip(current) { a, b -> a.toInt() - b.toInt() }
        return (difference.firstOrNull { it != 0 } ?: 0) > 0
    }

    suspend fun verify(input: InputStream, destination: File? = null) {
        require(size in 1..MAX_APK && checksum.matches(digest))
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var count = 0L
        destination?.outputStream().use { out ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                count += n
                require(count <= size)
                hash.update(buffer, 0, n)
                out?.write(buffer, 0, n)
            }
        }
        val actual = hash.digest().joinToString("") { "%02x".format(it) }
        require(count == size && digest == "sha256:$actual")
    }
}

@Serializable
private data class Feed(
    @SerialName("tag_name") val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val assets: List<Asset>
)

@Serializable
private data class Asset(
    val name: String,
    val size: Long,
    val digest: String? = null,
    @SerialName("browser_download_url") val url: String
)

internal fun parseRelease(json: String): ReleaseFile {
    val feed = format.decodeFromString<Feed>(json)
    require(!feed.draft && !feed.prerelease && semver.matches(feed.tag))
    val asset = feed.assets.single { it.name == "Telos.apk" }
    val release = ReleaseFile(feed.tag, requireNotNull(asset.digest), asset.size)
    require(asset.size in 1..MAX_APK && asset.url == release.url && checksum.matches(release.digest))
    return release
}

private fun URL.connectToGitHub() = (openConnection() as HttpsURLConnection).apply {
    connectTimeout = TIMEOUT
    readTimeout = TIMEOUT
    useCaches = false
    instanceFollowRedirects = false
    setRequestProperty("User-Agent", "Telos-Android")
}

internal fun latestRelease(): ReleaseFile {
    val connection = URL(FEED).connectToGitHub()
    return try {
        check(connection.responseCode == HttpURLConnection.HTTP_OK)
        val data = connection.inputStream.bufferedReader().use { reader ->
            buildString {
                val buffer = CharArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    require(length + n <= MAX_FEED)
                    append(buffer, 0, n)
                }
            }
        }
        parseRelease(data)
    } finally {
        connection.disconnect()
    }
}

internal suspend fun ReleaseFile.download(destination: File) {
    var connection = URL(url).connectToGitHub()
    try {
        if (connection.responseCode == HttpURLConnection.HTTP_MOVED_TEMP) {
            val target = URL(connection.getHeaderField("Location"))
            require(target.protocol == "https" && target.host == "release-assets.githubusercontent.com")
            connection.disconnect()
            connection = target.connectToGitHub()
        }
        check(connection.responseCode == HttpURLConnection.HTTP_OK)
        connection.inputStream.use { verify(it, destination) }
    } finally {
        connection.disconnect()
    }
}
