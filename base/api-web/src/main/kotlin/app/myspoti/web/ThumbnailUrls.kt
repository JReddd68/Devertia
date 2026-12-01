/* SPDX-License-Identifier: GPL-3.0-only */
package app.myspoti.web

import java.net.URI

/** Google image CDN size parameters describe a rendition, not the resolution of its source. */
object ThumbnailUrls {
    private val hosts = Regex("(?:lh|yt)\\d+\\.(?:googleusercontent\\.com|ggpht\\.com)")
    private val dimension = Regex("([whs])(\\d+)")

    /** Requests a larger rendition without changing the crop, format, query or aspect ratio. */
    fun google(url: String, minPx: Int): String {
        if (minPx <= 0) return url
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        if (uri.scheme != "https" || !hosts.matches(uri.host.orEmpty().lowercase()) || uri.rawUserInfo != null) return url
        val path = uri.rawPath.orEmpty()
        val eq = path.lastIndexOf('=')
        if (eq < 0) return url
        val parts = path.substring(eq + 1).split('-')
        val sizes = parts.mapNotNull { dimension.matchEntire(it)?.groupValues?.get(2)?.toIntOrNull() }
        val edge = sizes.maxOrNull()?.takeIf { it > 0 } ?: return url
        if (edge >= minPx) return url
        val resized = parts.joinToString("-") { part ->
            val match = dimension.matchEntire(part)
            val size = match?.groupValues?.get(2)?.toIntOrNull()
            if (size == null || size <= 0) part else match.groupValues[1] + ((size.toLong() * minPx + edge - 1) / edge)
        }
        val pathStart = url.indexOf("://") + 3 + uri.rawAuthority.length
        return url.replaceRange(pathStart + eq + 1, pathStart + path.length, resized)
    }
}
