package app.icloudjelszavak.vault

import java.net.URI

object DomainMatch {
    fun host(urlOrHost: String?): String? {
        if (urlOrHost.isNullOrBlank()) return null
        val trimmed = urlOrHost.trim()
        val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
        val host = runCatching { URI(candidate).host }.getOrNull()?.lowercase() ?: return null
        return host.removePrefix("www.").takeIf { it.isNotBlank() && !it.contains(' ') }
    }

    /** True when a saved site should be offered on this page. Subdomains of the saved host match. */
    fun matches(savedUrl: String?, pageDomain: String?): Boolean {
        val saved = host(savedUrl) ?: return false
        val page = host(pageDomain) ?: return false
        return saved == page || page.endsWith(".$saved")
    }

    fun sameSite(left: String?, right: String?): Boolean {
        val a = host(left)
        val b = host(right)
        if (a == null || b == null) return a == null && b == null
        return matches(left, right) || matches(right, left)
    }
}
