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
    }
}

object VersionComparator {
    fun isNewer(latest: String, current: String): Boolean {
        val latestSegments = numericPrefix(latest) ?: return false
        val currentSegments = numericPrefix(current) ?: return false
        if (hasPrereleaseSuffix(latest)) return false
        val size = maxOf(latestSegments.size, currentSegments.size)
        for (index in 0 until size) {
            val newer = latestSegments.getOrElse(index) { 0 }
            val existing = currentSegments.getOrElse(index) { 0 }
            if (newer != existing) return newer > existing
        }
        return false
    }

    private fun numericPrefix(value: String): List<Int>? {
        val normalized = value.trim().removePrefix("v").removePrefix("V")
        val match = VERSION_PREFIX.find(normalized) ?: return null
        return match.value.split('.').mapNotNull { it.toIntOrNull() }
    }

    private fun hasPrereleaseSuffix(value: String): Boolean {
        val normalized = value.trim().removePrefix("v").removePrefix("V")
        val match = VERSION_PREFIX.find(normalized) ?: return true
        return normalized.substring(match.range.last + 1).isNotBlank()
    }

    private val VERSION_PREFIX = Regex("^\\d+(?:\\.\\d+)*")
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class Available(val info: UpdateInfo) : UpdateCheckState
    data object UpToDate : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}
