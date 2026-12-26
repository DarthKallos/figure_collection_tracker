package com.example.figfolio.lookup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Looks products up by barcode or name while going easy on the free database: answers are
 * remembered, and requests are spaced out to stay within its short-term limits.
 */
internal class ProductSearch(
    private val cache: LookupCache,
    private val now: () -> Long = System::currentTimeMillis,
    private val fetch: (url: String) -> Web.Response = { Web.get(it) },
) {
    private enum class Kind { BARCODE, NAME }

    // UPCitemdb's short-term limits
    private val pacers = mapOf(
        Kind.BARCODE to Pacer(6, 60_000, now),
        Kind.NAME to Pacer(2, 30_000, now),
    )

    /** [onWait] is told how many seconds are left whenever a short-term limit has to pass first. */
    suspend fun byBarcode(code: String, onWait: (Int) -> Unit = {}): LookupResult =
        find(Kind.BARCODE, code, BarcodeDatabase.lookupUrl(code), onWait)

    suspend fun byName(query: String, onWait: (Int) -> Unit = {}): LookupResult {
        val q = query.trim().replace(Regex("\\s+"), " ")
        return find(Kind.NAME, q.lowercase(), BarcodeDatabase.searchUrl(q), onWait)
    }

    private suspend fun find(
        kind: Kind, term: String, url: String, onWait: (Int) -> Unit,
    ): LookupResult = withContext(Dispatchers.IO) {
        val key = "upcitemdb/$kind/$term"
        val saved = cache.get(key)
        if (saved != null && saved.fresh) return@withContext LookupResult(parse(kind, saved.body).orEmpty())
        val answer = ask(kind, url, onWait)
        val body = answer.body
        if (body != null) {
            val found = if (body == NOTHING) emptyList() else parse(kind, body)
                ?: return@withContext LookupResult(emptyList(), NOT_RESPONDING)
            cache.put(key, body, empty = found.isEmpty())
            return@withContext LookupResult(found)
        }
        // An old answer is better than none
        val old = saved?.let { parse(kind, it.body) }.orEmpty()
        if (old.isNotEmpty()) LookupResult(old) else LookupResult(emptyList(), answer.problem)
    }

    private fun parse(kind: Kind, body: String) = BarcodeDatabase.parse(body, onlyFigures = kind == Kind.NAME)

    /** What the database said: an answer worth remembering, or a problem to tell the user about. */
    private class Answer(val body: String? = null, val problem: String? = null)

    private suspend fun ask(kind: Kind, url: String, onWait: (Int) -> Unit): Answer {
        repeat(MAX_TRIES) { attempt ->
            pacers.getValue(kind).take(onWait)
            val response = fetch(url)
            when {
                response.ok -> return Answer(body = BarcodeDatabase.compact(response.body))
                response.code == 404 -> return Answer(body = NOTHING)
                response.code == 400 -> return Answer()
                response.code == 0 -> return Answer(problem = "Couldn't reach the product database. Check your connection.")
                response.code != 429 -> return Answer(problem = NOT_RESPONDING)
            }
            val wait = waitFor(response)
            if (isDailyLimit(response, wait)) return Answer(problem = dailyLimit(kind, now() + wait))
            // Asking again too early makes the database extend the wait, so allow a little extra
            if (attempt < MAX_TRIES - 1) countDown(wait.coerceIn(1_000, MAX_WAIT_MS) + 1_000, onWait)
        }
        return Answer(problem = "The free product database is busy. Try again in a minute.")
    }

    /** Milliseconds until the limit that was hit is over. */
    private fun waitFor(response: Web.Response): Long =
        response.header("Retry-After")?.toDoubleOrNull()?.let { (it * 1000).toLong() }
            ?: response.header("X-RateLimit-Reset")?.toLongOrNull()?.let { it * 1000 - now() }?.takeIf { it > 0 }
            ?: DEFAULT_WAIT_MS

    private fun isDailyLimit(response: Web.Response, wait: Long): Boolean =
        when (runCatching { JSONObject(response.body).optString("code") }.getOrNull()) {
            "EXCEED_LIMIT" -> true
            "TOO_FAST" -> false
            else -> wait > MAX_WAIT_MS
        }

    private fun dailyLimit(kind: Kind, resetsAt: Long): String {
        val zone = ZoneId.systemDefault()
        val reset = Instant.ofEpochMilli(resetsAt).atZone(zone)
        val today = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(reset)
        val until = if (resetsAt - now() < 2 * MAX_WAIT_MS) "later today or tomorrow" else "${dayName(reset.toLocalDate(), today)} at $time"
        return when (kind) {
            Kind.NAME -> "You've used today's free name searches. They're back $until. Barcodes have their own limit, so scanning may still work."
            Kind.BARCODE -> "You've used today's free barcode lookups. They're back $until. Searching by name has its own limit, so it may still work."
        }
    }

    private fun dayName(day: LocalDate, today: LocalDate) = if (day == today) "today" else "tomorrow"

    companion object {
        private const val MAX_TRIES = 3
        private const val MAX_WAIT_MS = 90_000L
        private const val DEFAULT_WAIT_MS = 30_000L
        private const val NOT_RESPONDING = "The product database isn't responding right now."
        /** Stands for "asked, and it isn't listed". */
        private const val NOTHING = "{}"

        @Volatile private var instance: ProductSearch? = null

        fun get(context: Context): ProductSearch = instance ?: synchronized(this) {
            instance ?: ProductSearch(LookupCache(File(context.applicationContext.cacheDir, "lookups")))
                .also { instance = it }
        }
    }
}
