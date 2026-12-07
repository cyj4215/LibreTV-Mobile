package com.cyj4215.libretvmobile.data.diagnostics

import com.cyj4215.libretvmobile.data.local.ServerCapabilities
import com.cyj4215.libretvmobile.data.local.ServerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticReportFactoryTest {
    @Test
    fun sanitizeServerOrigin_removesQueryAndFragment() {
        assertEquals(
            "https://tv.example.com:8443",
            DiagnosticReportFactory.sanitizeServerOrigin(
                "https://tv.example.com:8443/api?token=secret#fragment",
            ),
        )
    }

    @Test
    fun sanitizeServerOrigin_removesUserInfo() {
        assertEquals(
            "https://tv.example.com",
            DiagnosticReportFactory.sanitizeServerOrigin("https://user:pass@tv.example.com/path?x=1"),
        )
    }

    @Test
    fun sanitizeServerOrigin_rejectsNonHttpSchemes() {
        assertEquals("", DiagnosticReportFactory.sanitizeServerOrigin("ftp://tv.example.com"))
        assertEquals("", DiagnosticReportFactory.sanitizeServerOrigin("tv.example.com"))
        assertEquals("", DiagnosticReportFactory.sanitizeServerOrigin(""))
    }

    @Test
    fun report_containsVersionAndCounts() {
        val report = DiagnosticReportFactory.create(
            appVersion = "3.0C",
            serverOrigin = "https://tv.example.com",
            serverProfile = ServerProfile(
                version = "2.25.0",
                capabilities = ServerCapabilities(
                    hasDiscoveryDefaults = true,
                    hasLiveSources = false,
                    hasSubscriptions = true,
                ),
                lastCheckedAt = 1_000L,
            ),
            sourceCount = 4,
            liveSourceCount = 2,
        )

        assertEquals("3.0C", report.appVersion)
        assertEquals("https://tv.example.com", report.serverOrigin)
        assertEquals("2.25.0", report.serverVersion)
        assertEquals(4, report.sourceCount)
        assertEquals(2, report.liveSourceCount)
        assertTrue(report.capabilities.getValue("discoveryDefaults"))
        assertFalse(report.capabilities.getValue("liveSources"))
    }

    @Test
    fun report_excludesPasswordCookiePlaybackUrlAndTitles() {
        val report = DiagnosticReportFactory.create(
            appVersion = "3.0C",
            serverOrigin = "https://user:pass@tv.example.com/watch?token=secret",
            serverProfile = ServerProfile(
                version = "2.25.0",
                capabilities = ServerCapabilities(true, true, true),
                lastCheckedAt = 1_000L,
            ),
            sourceCount = 1,
            liveSourceCount = 1,
            lastErrorCategory = "Cookie: ltv_session=abc",
            lastHttpStatus = 401,
        )

        val text = DiagnosticReportFactory.toShareText(report)

        assertFalse(text.contains("pass@"))
        assertFalse(text.contains("token=secret"))
        assertFalse(text.contains("ltv_session"))
        assertFalse(text.contains("Cookie"))
        assertFalse(text.contains("https://cdn.example.com"))
        assertFalse(text.contains("历史标题"))
        assertFalse(text.contains("影片名"))
    }

    @Test
    fun toShareText_isStableForSameInput() {
        val report = DiagnosticReportFactory.create(
            appVersion = "3.0C",
            serverOrigin = "https://tv.example.com",
            serverProfile = null,
            sourceCount = 0,
            liveSourceCount = 0,
        )

        assertEquals(
            DiagnosticReportFactory.toShareText(report),
            DiagnosticReportFactory.toShareText(report),
        )
        assertTrue(DiagnosticReportFactory.toShareText(report).contains("尚未获取"))
    }
}
