package com.cyj4215.libretvmobile.data.update

import com.cyj4215.libretvmobile.data.api.ApiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class UpdateInfo(
    val latestVersion: String,
    val releaseUrl: String,
)

interface UpdateChecker {
    suspend fun latest(): ApiResult<UpdateInfo>
}

class GitHubUpdateChecker(
    private val client: OkHttpClient,
    private val repository: String = "cyj4215/LibreTV-Mobile",
    private val apiBaseUrl: String = "https://api.github.com",
) : UpdateChecker {
    override suspend fun latest(): ApiResult<UpdateInfo> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${apiBaseUrl.trimEnd('/')}/repos/$repository/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) {
                    return@use ApiResult.HttpFailure(
                        response.code,
                        "检查更新失败（HTTP ${response.code}）",
                    )
                }
                runCatching {
                    val root = JSONObject(body)
                    val tag = root.optString("tag_name").trim()
                    val url = root.optString("html_url").trim()
                    require(tag.isNotEmpty()) { "missing tag_name" }
                    require(url.startsWith("https://")) { "invalid html_url" }
                    ApiResult.Success(UpdateInfo(latestVersion = tag, releaseUrl = url))
                }.getOrElse {
                    ApiResult.ParseFailure("更新信息解析失败")
                }
            }
        } catch (error: java.io.IOException) {
            ApiResult.NetworkFailure("更新检查失败，请检查网络连接")
        } catch (error: Throwable) {
            ApiResult.NetworkFailure(error.message ?: "更新检查失败")
        }
    }
}

object VersionComparator {
    fun isNewer(latest: String, current: String): Boolean {
        val latestVersion = parse(latest) ?: return false
        val currentVersion = parse(current) ?: return false
        if (latestVersion.prerelease) return false
        val size = maxOf(latestVersion.numbers.size, currentVersion.numbers.size)
        for (index in 0 until size) {
            val newer = latestVersion.numbers.getOrElse(index) { 0 }
            val existing = currentVersion.numbers.getOrElse(index) { 0 }
            if (newer != existing) return newer > existing
        }
        val newerLetter = latestVersion.letter ?: '\u0000'
        val existingLetter = currentVersion.letter ?: '\u0000'
        return newerLetter > existingLetter
    }

    private data class ParsedVersion(
        val numbers: List<Int>,
        val letter: Char?,
        val prerelease: Boolean,
    )

    private fun parse(value: String): ParsedVersion? {
        val normalized = value.trim().removePrefix("v").removePrefix("V")
        val match = VERSION_PATTERN.find(normalized) ?: return null
        val numbers = match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
        if (numbers.isEmpty()) return null
        val suffix = match.groupValues[2].trim()
        val letter = if (suffix.length == 1 && suffix[0].isLetter()) {
            suffix[0].uppercaseChar()
        } else {
            null
        }
        return ParsedVersion(
            numbers = numbers,
            letter = letter,
            prerelease = suffix.isNotEmpty() && letter == null,
        )
    }

    private val VERSION_PATTERN = Regex("^(\\d+(?:\\.\\d+)*)(.*)$")
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class Available(val info: UpdateInfo) : UpdateCheckState
    data object UpToDate : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}
