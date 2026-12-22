package app.calm.launcher

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** The only way this app reaches the internet: HTTPS, to hosts named by the caller, with a size limit. */
object Net {
    fun text(url: String, hosts: Set<String>, maxBytes: Long = 256 * 1024): String =
        ByteArrayOutputStream().also { fetch(url, hosts, maxBytes, it) }.toString("UTF-8")

    fun fetch(url: String, hosts: Set<String>, maxBytes: Long, to: OutputStream, onBytes: (Long) -> Unit = {}) {
        var next = url
        repeat(4) {
            if (!allowed(next, hosts)) throw IOException("address not allowed")
            val c = URL(next).openConnection() as HttpsURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                c.instanceFollowRedirects = false // each hop is checked above
                c.setRequestProperty("User-Agent", "CalmLauncher")
                when (val code = c.responseCode) {
                    200 -> return copy(c, maxBytes, to, onBytes)
                    301, 302, 303, 307, 308 -> next = URI(next).resolve(c.getHeaderField("Location") ?: throw IOException("bad redirect")).toString()
                    404 -> throw NotFound()
                    else -> throw IOException("HTTP $code")
                }
            } catch (e: IllegalArgumentException) { throw IOException(e) } finally { c.disconnect() }
        }
        throw IOException("too many redirects")
    }

    class NotFound : IOException("not found")

    private fun copy(c: HttpsURLConnection, maxBytes: Long, to: OutputStream, onBytes: (Long) -> Unit) = c.inputStream.use { s ->
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw IOException("too long")
            to.write(buf, 0, n)
            onBytes(total)
        }
    }
}

/** True for an https address on exactly one of [hosts], with no login or odd port in it. */
fun allowed(url: String, hosts: Set<String>): Boolean {
    val u = try { URI(url) } catch (_: java.net.URISyntaxException) { return false }
    return u.scheme == "https" && u.host in hosts && u.rawUserInfo == null && (u.port == -1 || u.port == 443)
}

/** Compares versions such as "v0.10.0" and "0.9". Anything unreadable is never newer. */
fun isNewer(version: String, than: String): Boolean {
    fun parts(s: String): List<Int>? = s.removePrefix("v").split(".").map { it.toIntOrNull() ?: return null }
    val a = parts(version) ?: return false
    val b = parts(than) ?: return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 })
        if (d != 0) return d > 0
    }
    return false
}
