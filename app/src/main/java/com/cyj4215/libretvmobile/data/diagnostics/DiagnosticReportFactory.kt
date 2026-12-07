package com.cyj4215.libretvmobile.data.diagnostics

import com.cyj4215.libretvmobile.data.local.ServerProfile
import java.net.URI

object DiagnosticReportFactory {
    fun create(
        appVersion: String,
        serverOrigin: String,
        serverProfile: ServerProfile?,
        sourceCount: Int,
        liveSourceCount: Int,
        lastErrorCategory: String? = null,
        lastHttpStatus: Int? = null,
    ): DiagnosticReport {
        val capabilities = serverProfile?.capabilities
        return DiagnosticReport(
            appVersion = sanitizeToken(appVersion).orEmpty(),
            serverOrigin = sanitizeServerOrigin(serverOrigin),
            serverVersion = sanitizeToken(serverProfile?.version),
            capabilities = mapOf(
                "discoveryDefaults" to (capabilities?.hasDiscoveryDefaults ?: false),
                "liveSources" to (capabilities?.hasLiveSources ?: false),
                "subscriptions" to (capabilities?.hasSubscriptions ?: false),
            ),
            sourceCount = sourceCount.coerceAtLeast(0),
            liveSourceCount = liveSourceCount.coerceAtLeast(0),
            lastErrorCategory = sanitizeErrorCategory(lastErrorCategory),
            lastHttpStatus = lastHttpStatus?.takeIf { it in 100..599 },
        )
    }

    fun toShareText(report: DiagnosticReport): String = buildString {
        appendLine("LibreTV Mobile 诊断信息")
        appendLine("App 版本：${report.appVersion.ifBlank { "未知" }}")
        appendLine("服务端：${report.serverOrigin.ifBlank { "未配置" }}")
        appendLine("服务端版本：${report.serverVersion ?: "尚未获取"}")
        appendLine(
            "能力：发现默认=${yesNo(report.capabilities["discoveryDefaults"])}，" +
                "直播源=${yesNo(report.capabilities["liveSources"])}，" +
                "订阅=${yesNo(report.capabilities["subscriptions"])}",
        )
        appendLine("点播源数量：${report.sourceCount}")
        appendLine("直播源数量：${report.liveSourceCount}")
        appendLine("最近错误类别：${report.lastErrorCategory ?: "无"}")
        appendLine("最近 HTTP 状态：${report.lastHttpStatus ?: "无"}")
    }.trimEnd()

    fun sanitizeServerOrigin(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return ""
        val scheme = uri.scheme?.lowercase() ?: return ""
        if (scheme != "http" && scheme != "https") return ""
        val host = uri.host ?: return ""
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }

    private fun sanitizeToken(raw: String?): String? {
        val value = raw?.trim()?.take(48) ?: return null
        if (value.isEmpty()) return null
        return value
            .filter { it.isLetterOrDigit() || it in ".-_+" }
            .take(40)
            .ifEmpty { null }
    }

    private fun sanitizeErrorCategory(raw: String?): String? {
        val normalized = raw
            ?.trim()
            ?.lowercase()
            ?.replace(Regex("[^a-z_]"), "")
            ?: return null
        if (normalized.isEmpty()) return null
        val base = normalized.substringBefore('_')
        return base.takeIf { it in ALLOWED_ERROR_CATEGORIES }
    }

    private fun yesNo(value: Boolean?): String = if (value == true) "是" else "否"

    private val ALLOWED_ERROR_CATEGORIES = setOf("http", "network", "parse", "auth", "timeout")
}
