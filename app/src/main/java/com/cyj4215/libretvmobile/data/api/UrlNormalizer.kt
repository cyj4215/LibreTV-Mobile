package com.cyj4215.libretvmobile.data.api

import java.net.URI
import java.security.MessageDigest

object UrlNormalizer {
    fun normalizeBaseUrl(input: String): Result<String> = runCatching {
        val uri = parseWithDefaultScheme(input)
        require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
            "仅支持 http 或 https 地址"
        }
        require(uri.host != null) { "地址缺少有效主机名" }
        require(uri.rawUserInfo == null) { "服务器地址不能包含用户名或密码" }

        buildNormalizedUrl(uri, keepQuery = false, stripTrailingSlash = true)
    }

    fun apiUrl(baseUrl: String, path: String): String {
        val base = normalizeBaseUrl(baseUrl).getOrThrow()
        val cleanPath = path.trim().trimStart('/')
        require(cleanPath.isNotEmpty()) { "API 路径不能为空" }
        return "$base/$cleanPath"
    }

    fun canonicalSourceUrl(input: String): Result<String> = runCatching {
        val uri = parseWithDefaultScheme(input)
        require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
            "仅支持 http 或 https 片源地址"
        }
        require(uri.host != null) { "片源地址缺少有效主机名" }

        buildNormalizedUrl(uri, keepQuery = true, stripTrailingSlash = true)
    }

    fun isSameOrigin(first: String, second: String): Boolean {
        val a = runCatching { parseWithDefaultScheme(first) }.getOrNull() ?: return false
        val b = runCatching { parseWithDefaultScheme(second) }.getOrNull() ?: return false
        if (a.scheme == null || b.scheme == null || a.host == null || b.host == null) return false
        return a.scheme.equals(b.scheme, true) &&
            a.host.equals(b.host, true) &&
            effectivePort(a) == effectivePort(b)
    }

    fun sourceId(url: String): String {
        val canonical = canonicalSourceUrl(url).getOrElse { url.trim() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun parseWithDefaultScheme(input: String): URI {
        val trimmed = input.trim()
        require(trimmed.isNotEmpty()) { "地址不能为空" }
        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        return URI(withScheme)
    }

    private fun buildNormalizedUrl(
        uri: URI,
        keepQuery: Boolean,
        stripTrailingSlash: Boolean,
    ): String {
        val scheme = uri.scheme.lowercase()
        val host = uri.host.lowercase()
        val port = effectivePort(uri)
        val authority = buildString {
            append(host)
            if ((scheme == "http" && port != 80) || (scheme == "https" && port != 443)) {
                append(':').append(port)
            }
        }
        var path = uri.rawPath.orEmpty()
        if (stripTrailingSlash) path = path.trimEnd('/')
        val query = if (keepQuery) uri.rawQuery else null
        return buildString {
            append(scheme).append("://").append(authority).append(path)
            if (!query.isNullOrBlank()) append('?').append(query)
        }
    }

    private fun effectivePort(uri: URI): Int = when {
        uri.port != -1 -> uri.port
        uri.scheme.equals("http", true) -> 80
        uri.scheme.equals("https", true) -> 443
        else -> -1
    }
}
