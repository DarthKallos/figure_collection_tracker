package com.example.figfolio.lookup

import org.json.JSONArray
import org.json.JSONObject

/**
 * UPCitemdb, a product database that needs no account. Its free service allows
 * about 100 requests a day, of which 20 can be searches by name.
 */
object BarcodeDatabase {

    private const val BASE = "https://api.upcitemdb.com/prod/trial"

    fun lookupUrl(code: String) = "$BASE/lookup?upc=${Web.enc(code)}"

    /** [offset] is where to continue from, as given by [nextOffset]. */
    fun searchUrl(query: String, offset: Int = 0): String {
        val page = if (offset > 0) "&offset=$offset" else ""
        return "$BASE/search?s=${Web.enc(searchText(query))}&match_mode=0&type=product$page"
    }

    /** Helps the search along: line names on their own also match lots of unrelated products. */
    internal fun searchText(query: String): String {
        val brand = lineBrands.entries.firstOrNull { (line, _) -> query.contains(line, ignoreCase = true) }?.value
        return when {
            brand != null && !query.contains(brand, ignoreCase = true) -> "$brand $query"
            brand != null || TitleParser.parse(query).line != null || mentionsFigure(query) -> query
            else -> "$query figure"
        }
    }

    private val lineBrands = mapOf("lightning collection" to "Power Rangers", "black series" to "Star Wars")

    /** Where the next results start, or 0 when there are no more. */
    fun nextOffset(body: String, current: Int): Int =
        runCatching { JSONObject(body).optInt("offset") }.getOrDefault(0).takeIf { it > current } ?: 0

    private val figureWords = Regex(
        """(?i)\b(?:figures?|figurines?|amiibo|nendoroid|figma|figuarts|funko|pop!|statue|toys?|collectibles?|bobble-?heads?|model kits?|dolls?|parade|bust)""",
    )

    private val otherGoods = Regex(
        """(?i)\b(?:t-?shirts?|shirts?|hoodies?|sweatshirts?|socks|hats?|apparel|clothing|costumes?|mugs?|cups?|kitchen|posters?|dvds?|blu-?rays?|movies|music|books?|comics?|paperback|hardcover|video games?|software|puzzles?|stickers?|decals?|backpacks?|luggage|bedding|blankets?|lamps?|lighting|jewelry|electronics|automotive|phone cases?)\b""",
    )

    fun mentionsFigure(text: String) = figureWords.containsMatchIn(text)

    /** Drops the shop prices, which are most of the answer and aren't used. */
    fun compact(body: String): String = runCatching {
        val root = JSONObject(body)
        val items = root.getJSONArray("items")
        for (i in 0 until items.length()) items.optJSONObject(i)?.remove("offers")
        root.toString()
    }.getOrDefault(body)

    /** Null when [body] isn't an answer from the database, such as a Wi-Fi sign-in page. */
    fun parse(body: String, onlyFigures: Boolean): List<FigureCandidate>? {
        val items = runCatching { JSONObject(body).optJSONArray("items") }.getOrNull() ?: return null
        return (0 until items.length()).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val title = o.text("title") ?: return@mapNotNull null
            // A name search also returns shirts, mugs and games. Many figures have no category
            // and don't say "figure", so only leave out what is clearly something else.
            val about = "$title ${o.text("category").orEmpty()}"
            if (onlyFigures && !mentionsFigure(about) && otherGoods.containsMatchIn(about)) return@mapNotNull null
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
