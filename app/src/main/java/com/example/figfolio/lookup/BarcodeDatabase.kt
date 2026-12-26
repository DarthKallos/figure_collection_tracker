package com.example.figfolio.lookup

import org.json.JSONArray
import org.json.JSONObject

/**
 * UPCitemdb, a product database that needs no account. Its free service allows
 * about 100 requests a day, of which 20 can be searches by name.
 */
object BarcodeDatabase {

    private const val BASE = "https://api.upcitemdb.com/prod/trial"

    fun byBarcode(code: String): LookupResult =
        toResult(Web.get("$BASE/lookup?upc=${Web.enc(code)}"), onlyFigures = false)

    fun byName(query: String): LookupResult {
        val q = if (figureWords.containsMatchIn(query)) query else "$query figure"
        return toResult(Web.get("$BASE/search?s=${Web.enc(q)}&match_mode=0&type=product"), onlyFigures = true)
    }

    private fun toResult(response: Web.Response, onlyFigures: Boolean): LookupResult = when {
        response.ok -> LookupResult(parse(response.body, onlyFigures))
        response.code == 429 -> LookupResult(
            emptyList(),
            "The free product database has reached its limit. Wait a minute and try again. If it still doesn't work, the daily limit resets tomorrow.",
        )
        // 400 and 404 mean the code isn't valid or isn't listed
        response.code in setOf(400, 404) -> LookupResult(emptyList())
        response.code == 0 -> LookupResult(emptyList(), "Couldn't reach the product database. Check your connection.")
        else -> LookupResult(emptyList(), "The product database isn't responding right now.")
    }

    private val figureWords = Regex(
        """(?i)\b(?:figures?|figurines?|amiibo|nendoroid|figma|figuarts|funko|pop!|statue|toys?|collectibles?|bobble-?heads?|model kits?|dolls?|parade|bust)""",
    )

    fun parse(body: String, onlyFigures: Boolean): List<FigureCandidate> {
        val items = runCatching { JSONObject(body).optJSONArray("items") }.getOrNull() ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val title = o.text("title") ?: return@mapNotNull null
            // A name search also returns shirts, mugs and games
            val looksRight = figureWords.containsMatchIn("$title ${o.text("category").orEmpty()}")
            if (onlyFigures && !looksRight) return@mapNotNull null
            val parsed = TitleParser.parse(title, o.text("brand"))
            FigureCandidate(
                name = title,
                type = parsed.type,
                line = parsed.line,
                lineNumber = parsed.lineNumber,
                maker = parsed.maker,
                scale = parsed.scale,
                barcode = o.text("upc") ?: o.text("ean"),
                description = o.text("description"),
                images = o.optJSONArray("images").strings().map(Web::https).distinct(),
                source = "UPCitemdb",
            )
        }
    }
}

internal fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList()
    else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
