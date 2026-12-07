package com.cyj4215.libretvmobile.data.diagnostics

data class DiagnosticReport(
    val appVersion: String,
    val serverOrigin: String,
    val serverVersion: String?,
    val capabilities: Map<String, Boolean>,
    val sourceCount: Int,
    val liveSourceCount: Int,
    val lastErrorCategory: String? = null,
    val lastHttpStatus: Int? = null,
)
