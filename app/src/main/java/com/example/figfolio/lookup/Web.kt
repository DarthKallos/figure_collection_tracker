package com.example.figfolio.lookup

import com.example.figfolio.BuildConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

/** A small HTTP helper shared by the lookups. */
internal object Web {

    /** [code] is 0 when there was no answer at all (offline, timeout, blocked). */
    class Response(val code: Int, val body: String) {
        val ok get() = code in 200..299
    }

    private const val MAX_BYTES = 3_000_000

    fun get(url: String, accept: String = "application/json"): Response = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 12_000
        conn.setRequestProperty("User-Agent", "Figfolio/${BuildConfig.VERSION_NAME} (Android figure collection app)")
        conn.setRequestProperty("Accept", accept)
        try {
            val code = conn.responseCode
            if (code !in 200..299) Response(code, "")
            else {
                val charset = Regex("""charset=["']?([\w-]+)""", RegexOption.IGNORE_CASE)
                    .find(conn.contentType.orEmpty())?.groupValues?.get(1)
                    ?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(16_384)
                    while (out.size() < MAX_BYTES) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                }
                Response(code, String(out.toByteArray(), charset))
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Response(0, "")
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** Android refuses plain http, and nearly every site also serves https. */
    fun https(url: String): String = if (url.startsWith("http://")) "https://" + url.drop(7) else url
}
