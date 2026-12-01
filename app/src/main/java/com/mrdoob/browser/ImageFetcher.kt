package com.mrdoob.browser

import android.util.Base64
import android.webkit.CookieManager
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads an image (or 3D model) for the Network > Response preview from the app itself, the way the
 * page would have requested it: same cookies, a Referer, the WebView's user agent. Images that come
 * from <img> tags or CSS never pass through fetch/XHR, so the page has no copy of them to hand over,
 * and the panel's own WebView cannot load many of them (hotlink protection, cookies, referrer rules).
 */
object ImageFetcher {

    private const val MAX_BYTES = 15 * 1024 * 1024
    private const val MAX_REDIRECTS = 6

    class Image(val bytes: ByteArray, val mime: String)

    /** Returns a data: URL, or "" when the response is missing, too large, or not an image/model. */
    fun fetch(url: String, referer: String?, userAgent: String): String {
        val image = fetchBytes(url, referer, userAgent) ?: return ""
        return "data:${image.mime};base64," + Base64.encodeToString(image.bytes, Base64.NO_WRAP)
    }

    /** Decodes a data: URL (as produced by the panel) back into bytes; null when it isn't one. */
    fun decodeDataUrl(dataUrl: String): Image? {
        if (!dataUrl.startsWith("data:")) return null
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return null
        val header = dataUrl.substring(5, comma)
        val payload = dataUrl.substring(comma + 1)
        val mime = header.substringBefore(';').ifBlank { "application/octet-stream" }
        val bytes = try {
            if (header.contains(";base64")) Base64.decode(payload, Base64.DEFAULT)
            else android.net.Uri.decode(payload).toByteArray(Charsets.UTF_8)
        } catch (_: Exception) { return null }
        if (bytes.isEmpty()) return null
        // A page blob without a type arrives as octet-stream: recognise the real format from the bytes.
        val real = if (mime.startsWith("image/") || mime.startsWith("model/")) mime else sniff(bytes) ?: mime
        return Image(bytes, real)
    }

    /** Downloads the image bytes with its mime type, or null when it is missing, too large or not an image/model. */
    fun fetchBytes(url: String, referer: String?, userAgent: String): Image? {
        if (!(url.startsWith("http://") || url.startsWith("https://"))) return null
        var current = url
        var redirects = 0
        while (true) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(current).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.instanceFollowRedirects = false
                conn.requestMethod = "GET"
                if (userAgent.isNotBlank()) conn.setRequestProperty("User-Agent", userAgent)
                conn.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                if (!referer.isNullOrEmpty()) conn.setRequestProperty("Referer", referer)
                CookieManager.getInstance().getCookie(current)?.takeIf { it.isNotEmpty() }
                    ?.let { conn.setRequestProperty("Cookie", it) }

                val status = conn.responseCode
                if (status in 300..399) {
                    val location = conn.getHeaderField("Location") ?: return null
                    if (++redirects > MAX_REDIRECTS) return null
                    current = URL(URL(current), location).toString()
                    continue
                }
                if (status !in 200..299) return null

                val declared = conn.contentLengthLong
                if (declared > MAX_BYTES) return null
                val out = ByteArrayOutputStream()
                conn.inputStream.use { s ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = s.read(buf)
                        if (n < 0) break
                        if (out.size() + n > MAX_BYTES) return null
                        out.write(buf, 0, n)
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return null
                val mime = mimeFor(conn.contentType, bytes, current) ?: return null
                return Image(bytes, mime)
            } catch (_: Exception) {
                return null
            } finally {
                conn?.disconnect()
            }
        }
    }

    private fun mimeFor(contentType: String?, b: ByteArray, url: String): String? {
        val declared = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (declared.startsWith("image/") || declared.startsWith("model/")) return declared
        sniff(b)?.let { return it }
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        return when {
            path.endsWith(".glb") -> "model/gltf-binary"
            path.endsWith(".gltf") -> "model/gltf+json"
            else -> null
        }
    }

    private fun sniff(b: ByteArray): String? {
        fun at(i: Int, vararg v: Int) = b.size > i + v.size - 1 && v.indices.all { (b[i + it].toInt() and 0xFF) == v[it] }
        fun ascii(i: Int, s: String) = b.size >= i + s.length && s.indices.all { b[i + it].toInt().toChar() == s[it] }
        return when {
            at(0, 0x89, 0x50, 0x4E, 0x47) -> "image/png"
            at(0, 0xFF, 0xD8, 0xFF) -> "image/jpeg"
            ascii(0, "GIF8") -> "image/gif"
            ascii(0, "RIFF") && ascii(8, "WEBP") -> "image/webp"
            ascii(0, "BM") -> "image/bmp"
            at(0, 0, 0, 1, 0) -> "image/x-icon"
            ascii(4, "ftypavif") || ascii(4, "ftypavis") -> "image/avif"
            ascii(0, "glTF") -> "model/gltf-binary"
            String(b, 0, minOf(b.size, 512), Charsets.UTF_8).trimStart().let {
                it.startsWith("<svg") || (it.startsWith("<?xml") && it.contains("<svg"))
            } -> "image/svg+xml"
            else -> null
        }
    }
}
