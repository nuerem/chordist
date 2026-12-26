package com.fretflow.app.updater

import com.fretflow.app.BuildConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * GitHub Releases auto-updater.
 *
 * Talks to the public GitHub REST API with HttpURLConnection (zero extra
 * dependencies): latest-release lookup, full release list for the changelog,
 * APK download with progress and SHA-256 verification against either the
 * asset digest or the release's checksums.txt. Owner/repo come from
 * BuildConfig (baked at build time from the git remote / CI environment).
 */
class GitHubUpdateManager(
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val owner: String = defaultOwner(),
    private val repo: String = defaultRepo(),
) {
    companion object {
        fun defaultOwner(): String = BuildConfig.GITHUB_OWNER.ifBlank { "nuerem" }
        fun defaultRepo(): String = BuildConfig.GITHUB_REPO.ifBlank { "chordist" }
    }

    private val apiBase = "https://api.github.com/repos/$owner/$repo"

    suspend fun fetchLatestRelease(): AppRelease? = withContext(io) {
        val text = httpGet("$apiBase/releases/latest") ?: return@withContext null
        runCatching { parseRelease(JSONObject(text)) }.getOrNull()
    }

    suspend fun fetchReleases(limit: Int = 30): List<AppRelease> = withContext(io) {
        val text = httpGet("$apiBase/releases?per_page=$limit") ?: return@withContext emptyList()
        runCatching {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                runCatching { parseRelease(arr.getJSONObject(i)) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    /** Full check used by both the silent 24h poll and the manual button. */
    suspend fun checkForUpdate(currentVersion: String, skippedVersion: String?): UpdateCheck {
        val latest = fetchLatestRelease()
            ?: return UpdateCheck.Failed("Could not reach GitHub. Check your connection and try again.")
        if (!Semver.isNewer(latest.tagName, currentVersion)) return UpdateCheck.UpToDate
        if (!skippedVersion.isNullOrBlank() && skippedVersion == latest.tagName) return UpdateCheck.UpToDate
        return UpdateCheck.Available(latest)
    }

    suspend fun downloadApk(
        release: AppRelease,
        asset: ReleaseAsset,
        destDir: File,
        onProgress: (Float) -> Unit = {},
    ): DownloadResult = withContext(io) {
        try {
            destDir.mkdirs()
            val dest = File(destDir, asset.name.ifBlank { "FretFlow3D-update.apk" })
            val conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "FretFlow3D-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext DownloadResult.Failed("Download failed (HTTP $code).")
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: asset.sizeBytes
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        if (total > 0) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect()
            onProgress(1f)
            val sha = sha256Hex(dest)
            val expected = expectedChecksum(release, asset)
            val verified = expected != null && expected.equals(sha, ignoreCase = true)
            DownloadResult.Success(dest, verified, sha)
        } catch (e: Exception) {
            DownloadResult.Failed("Download failed: ${e.message ?: "network error"}")
        }
    }

    suspend fun sha256Hex(file: File): String = withContext(io) { sha256Of(file) }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun expectedChecksum(release: AppRelease, asset: ReleaseAsset): String? {
        asset.digest?.let { d ->
            val hex = d.substringAfter(":", d)
            if (hex.length >= 32) return hex.lowercase()
        }
        val checksums = release.checksumsAsset() ?: return null
        val text = withContext(io) { httpGet(checksums.downloadUrl) } ?: return null
        return text.lineSequence()
            .firstOrNull { it.contains(asset.name) }
            ?.trim()?.split(Regex("\\s+"))?.firstOrNull()
            ?.lowercase()
            ?.takeIf { it.length >= 32 }
    }

    private fun httpGet(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "FretFlow3D-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.bufferedReader()?.use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun parseRelease(o: JSONObject): AppRelease {
        val assetsArr = o.optJSONArray("assets")
        val assets = if (assetsArr == null) emptyList() else (0 until assetsArr.length()).mapNotNull { i ->
            val a = assetsArr.optJSONObject(i) ?: return@mapNotNull null
            ReleaseAsset(
                name = a.optString("name"),
                downloadUrl = a.optString("browser_download_url"),
                sizeBytes = a.optLong("size", 0),
                digest = a.optString("digest").ifBlank { null },
            )
        }
        return AppRelease(
            tagName = o.optString("tag_name"),
            name = o.optString("name"),
            body = o.optString("body"),
            publishedAt = o.optString("published_at"),
            htmlUrl = o.optString("html_url"),
            isPrerelease = o.optBoolean("prerelease"),
            assets = assets,
        )
    }
}
