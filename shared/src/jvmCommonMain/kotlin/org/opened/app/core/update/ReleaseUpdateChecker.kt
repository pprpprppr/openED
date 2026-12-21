package org.opened.app.core.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.opened.app.core.AppBuildInfo
import java.util.concurrent.TimeUnit

enum class UpdatePlatform {
    ANDROID,
    LINUX,
    WINDOWS,
    OTHER
}

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubLatestRelease(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class UpdateCheckResult(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val releaseUrl: String,
    val downloadUrl: String,
    val assetName: String? = null
)

object ReleaseUpdateChecker {
    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/pprpprppr/openED/releases/latest"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun detectCurrentPlatform(): UpdatePlatform {
        val vmName = System.getProperty("java.vm.name").orEmpty().lowercase()
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            vmName.contains("dalvik") || vmName.contains("art") ||
                System.getProperty("java.vendor").orEmpty().lowercase().contains("android") -> UpdatePlatform.ANDROID
            osName.contains("win") -> UpdatePlatform.WINDOWS
            osName.contains("linux") -> UpdatePlatform.LINUX
            else -> UpdatePlatform.OTHER
        }
    }

    fun normalizeVersion(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V").substringBefore("-").trim()
    }

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latestParts = normalizeVersion(latestTag).split('.').map { it.toIntOrNull() ?: 0 }
        val currentParts = normalizeVersion(currentVersion).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    fun selectAssetForPlatform(
        assets: List<GitHubReleaseAsset>,
        platform: UpdatePlatform
    ): GitHubReleaseAsset? {
        return when (platform) {
            UpdatePlatform.ANDROID -> assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            UpdatePlatform.LINUX -> assets.firstOrNull { it.name.endsWith(".deb", ignoreCase = true) }
            UpdatePlatform.WINDOWS -> assets.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
            UpdatePlatform.OTHER -> null
        }
    }

    fun evaluateReleaseJson(
        rawJson: String,
        currentVersion: String = AppBuildInfo.VERSION_NAME,
        platform: UpdatePlatform = detectCurrentPlatform()
    ): UpdateCheckResult {
        val release = json.decodeFromString(GitHubLatestRelease.serializer(), rawJson)
        val latestNormalized = normalizeVersion(release.tagName)
        val asset = selectAssetForPlatform(release.assets, platform)
        val fallbackUrl = release.htmlUrl.ifBlank { "https://github.com/pprpprppr/openED/releases/latest" }
        return UpdateCheckResult(
            currentVersion = normalizeVersion(currentVersion),
            latestVersion = latestNormalized,
            hasUpdate = latestNormalized.isNotBlank() && isNewerVersion(latestNormalized, currentVersion),
            releaseUrl = fallbackUrl,
            downloadUrl = asset?.browserDownloadUrl?.takeIf { it.isNotBlank() } ?: fallbackUrl,
            assetName = asset?.name?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun checkLatestRelease(
        currentVersion: String = AppBuildInfo.VERSION_NAME,
        platform: UpdatePlatform = detectCurrentPlatform()
    ): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "openED/${normalizeVersion(currentVersion)}")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("GitHub returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) error("Empty response from GitHub")
                evaluateReleaseJson(body, currentVersion = currentVersion, platform = platform)
            }
        }
    }
}
