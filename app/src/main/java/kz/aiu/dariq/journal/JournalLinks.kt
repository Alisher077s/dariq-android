package kz.aiu.dariq.journal

import java.net.URI

fun trustedLink(value: String?): String? = try {
    val uri = URI(value?.trim().orEmpty())
    val host = uri.host?.lowercase().orEmpty()
    if (uri.scheme in setOf("http", "https") && uri.userInfo == null && uri.port == -1 &&
        (host == "fda.gov" || host.endsWith(".fda.gov") || host == "www.gov.kz" || host == "gov.kz"))
        URI("https", null, host, -1, uri.path, uri.query, uri.fragment).toString() else null
} catch (_: Exception) { null }
