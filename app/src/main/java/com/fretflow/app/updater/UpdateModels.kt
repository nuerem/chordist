package com.fretflow.app.updater

/**
 * Semantic-version helpers + GitHub release models for the auto-updater.
 * Pure Kotlin (no Android types) so the compare logic is unit-testable.
 */
object Semver {
    /** Parses "2.0.0", "v2.0.0", "2.0" into [major, minor, patch] (missing = 0). */
    fun parse(version: String): List<Int> {
        val clean = version.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-").substringBefore("+")
        val parts = clean.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        return listOf(parts.getOrElse(0) { 0 }, parts.getOrElse(1) { 0 }, parts.getOrElse(2) { 0 })
    }

    /** @return >0 when [a] is newer than [b], 0 when equal, <0 when older. */
    fun compare(a: String, b: String): Int {
        val pa = parse(a); val pb = parse(b)
        for (i in 0..2) {
            if (pa[i] != pb[i]) return pa[i].compareTo(pb[i])
        }
        return 0
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0
}

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0,
    val digest: String? = null, // "sha256:<hex>" when the API provides it
)

data class AppRelease(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val isPrerelease: Boolean = false,
    val assets: List<ReleaseAsset> = emptyList(),
) {
    val versionLabel: String get() = tagName.removePrefix("v").removePrefix("V")

    /** The installable APK asset: prefer a "release" build, else the first APK. */
    fun apkAsset(): ReleaseAsset? {
        val apks = assets.filter { it.name.lowercase().endsWith(".apk") }
        return apks.firstOrNull { it.name.lowercase().contains("release") }
            ?: apks.firstOrNull { !it.name.lowercase().contains("debug") }
            ?: apks.firstOrNull()
    }

    fun checksumsAsset(): ReleaseAsset? =
        assets.firstOrNull { it.name.lowercase() == "checksums.txt" }
}

sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    data class Available(val release: AppRelease) : UpdateCheck
    data class Failed(val message: String) : UpdateCheck
}

sealed interface DownloadResult {
    data class Success(val file: java.io.File, val verified: Boolean, val sha256: String) : DownloadResult
    data class Failed(val message: String) : DownloadResult
}
