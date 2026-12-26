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
 * Looks products up by barcode or name while going easy on the free databases: answers are
 * remembered, requests are spaced out, and a second database is used when the first has no answer.
 */
internal class ProductSearch(
    private val cache: LookupCache,
    private val fallbackKey: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
    private val fetch: (url: String, bearer: String?) -> Web.Response = { url, bearer -> Web.get(url, bearer = bearer) },
) {
    private enum class Kind { BARCODE, NAME }

    // UPCitemdb's short-term limits
    private val pacers = mapOf(
        Kind.BARCODE to Pacer(6, 60_000, now),
        Kind.NAME to Pacer(2, 30_000, now),
    )

    /** [onWait] is told how many seconds are left whenever a short-term limit has to pass first. */
    suspend fun byBarcode(code: String, onWait: (Int) -> Unit = {}): LookupResult =
        find(Kind.BARCODE, code, BarcodeDatabase.lookupUrl(code), UpcDatabase.lookupUrl(code), onWait)

    suspend fun byName(query: String, onWait: (Int) -> Unit = {}): LookupResult {
        val q = query.trim().replace(Regex("\\s+"), " ")
        return find(Kind.NAME, q.lowercase(), BarcodeDatabase.searchUrl(q), UpcDatabase.searchUrl(q), onWait)
    }

    private suspend fun find(
        kind: Kind, term: String, url: String, fallbackUrl: String, onWait: (Int) -> Unit,
    ): LookupResult = withContext(Dispatchers.IO) {
        val first = cached("upcitemdb/$kind/$term", { BarcodeDatabase.parse(it, onlyFigures = kind == Kind.NAME) }) {
            askMain(kind, url, onWait)
        }
        val key = fallbackKey()
        if (first.candidates.isNotEmpty() || key.isBlank()) return@withContext first

        val second = cached("upcdatabase/$kind/$term", UpcDatabase::parse) { askFallback(fallbackUrl, key) }
        when {
            second.candidates.isNotEmpty() -> second
            // Both failed: say why for each
            else -> LookupResult(emptyList(), listOfNotNull(first.problem, second.problem).distinct()
                .joinToString(" ").ifEmpty { null })
        }
    }

    /** What a database said: an answer worth remembering, or a problem to tell the user about. */
    private class Answer(val body: String? = null, val problem: String? = null)

    private suspend fun cached(
        key: String, parse: (String) -> List<FigureCandidate>?, ask: suspend () -> Answer,
    ): LookupResult {
        val saved = cache.get(key)
        if (saved != null && saved.fresh) return LookupResult(parse(saved.body).orEmpty())
        val answer = ask()
        val body = answer.body
        if (body != null) {
            val found = if (body == NOTHING) emptyList() else parse(body)
                ?: return LookupResult(emptyList(), NOT_RESPONDING)
            cache.put(key, body, empty = found.isEmpty())
            return LookupResult(found)
        }
        // An old answer is better than none
        val old = saved?.let { parse(it.body) }.orEmpty()
        return if (old.isNotEmpty()) LookupResult(old) else LookupResult(emptyList(), answer.problem)
    }

    private suspend fun askMain(kind: Kind, url: String, onWait: (Int) -> Unit): Answer {
        repeat(MAX_TRIES) { attempt ->
            pacers.getValue(kind).take(onWait)
            val response = fetch(url, null)
            when {
                response.ok -> return Answer(body = BarcodeDatabase.compact(response.body))
                response.code == 404 -> return Answer(body = NOTHING)
                response.code == 400 -> return Answer()
                response.code == 0 -> return Answer(problem = OFFLINE)
                response.code != 429 -> return Answer(problem = NOT_RESPONDING)
            }
            val wait = waitFor(response)
            if (isDailyLimit(response, wait)) return Answer(problem = dailyLimit(kind, now() + wait))
            // Asking again too early makes the database extend the wait, so allow a little extra
            if (attempt < MAX_TRIES - 1) countDown(wait.coerceIn(1_000, MAX_WAIT_MS) + 1_000, onWait)
        }
        return Answer(problem = "The free product database is busy. Try again in a minute.")
    }

    private fun askFallback(url: String, key: String): Answer {
        val response = fetch(url, key)
        val left = response.header(if ("/search/" in url) "APILimit-Search" else "APILimit-Lookups")?.toIntOrNull()
        return when {
            response.ok -> Answer(body = response.body)
            response.code == 429 || (left != null && left <= 0) ->
                Answer(problem = "UPCDatabase.org has reached its daily limit too.")
            // Its documentation gives both of these for "no results"
            response.code in setOf(400, 404) -> Answer(body = NOTHING)
            response.code == 0 -> Answer(problem = OFFLINE)
            response.code in setOf(401, 403) ->
                Answer(problem = "UPCDatabase.org didn't accept your key. Check it in Settings.")
            else -> Answer(problem = "UPCDatabase.org isn't responding right now.")
        }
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
        private const val OFFLINE = "Couldn't reach the product database. Check your connection."
        /** Stands for "asked, and it isn't listed". */
        private const val NOTHING = "{}"

        const val PREFS = "figfolio_prefs"
        const val KEY_PREF = "upcdatabase_key"

        @Volatile private var instance: ProductSearch? = null

        fun get(context: Context): ProductSearch = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ProductSearch(
                    LookupCache(File(app.cacheDir, "lookups")),
                    fallbackKey = { prefs.getString(KEY_PREF, "").orEmpty() },
                ).also { instance = it }
            }
        }

        /** Tries [key] with one lookup. Null means it works, otherwise what went wrong. */
        suspend fun checkFallbackKey(
            key: String,
            fetch: (String, String?) -> Web.Response = { url, bearer -> Web.get(url, bearer = bearer) },
        ): String? = withContext(Dispatchers.IO) {
            val response = fetch(UpcDatabase.lookupUrl("0889698473941"), key)
            when {
                // "Not listed" still means the key was accepted
                response.code == 404 || (response.ok && UpcDatabase.parse(response.body) != null) -> null
                response.code in setOf(401, 403) -> "UPCDatabase.org didn't accept that key. Copy it again and check nothing is missing."
                response.code == 0 -> "Couldn't reach UPCDatabase.org. Check your connection."
                else -> "UPCDatabase.org isn't responding as expected. Try again later."
            }
        }
    }
}
