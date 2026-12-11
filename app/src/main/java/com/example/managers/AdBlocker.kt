package com.example.managers

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

class AdBlocker {
    private val blockedDomains = setOf(
        "doubleclick.net",
        "googleadservices.com",
        "adservice.google.com",
        "googlesyndication.com",
        "adnxs.com",
        "scorecardresearch.com",
        "applovin.com",
        "taboola.com",
        "outbrain.com",
        "adcolony.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "adform.net"
    )

    private val blockedPatterns = listOf(
        Regex(".*ads.*", RegexOption.IGNORE_CASE),
        Regex(".*banner.*", RegexOption.IGNORE_CASE),
        Regex(".*popunder.*", RegexOption.IGNORE_CASE),
        Regex(".*tracker.*", RegexOption.IGNORE_CASE),
        Regex(".*analytics.*", RegexOption.IGNORE_CASE),
        Regex(".*/ad/.*", RegexOption.IGNORE_CASE),
        Regex(".*/ads/.*", RegexOption.IGNORE_CASE),
        Regex(".*adserver.*", RegexOption.IGNORE_CASE),
        Regex(".*telemetry.*", RegexOption.IGNORE_CASE),
        Regex(".*flog.*", RegexOption.IGNORE_CASE)
    )

    fun shouldIntercept(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url?.toString() ?: return null
        val host = request.url?.host ?: return null

        // Domain checks
        val isBlockedDomain = blockedDomains.any { host.contains(it) }
        if (isBlockedDomain) {
            return createEmptyResponse()
        }

        // Pattern checks
        val isBlockedPattern = blockedPatterns.any { it.containsMatchIn(url) }
        if (isBlockedPattern) {
            return createEmptyResponse()
        }

        return null
    }

    private fun createEmptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            ByteArrayInputStream("".toByteArray())
        )
    }
}
