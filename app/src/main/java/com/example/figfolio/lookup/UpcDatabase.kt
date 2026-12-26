package com.example.figfolio.lookup

import org.json.JSONObject

/**
 * UPCDatabase.org, asked only when UPCitemdb has no answer. It needs a free key, which the
 * user can add in Settings. The free plan allows 100 lookups and 25 searches a day.
 */
internal object UpcDatabase {

    private const val BASE = "https://api.upcdatabase.org"

    fun lookupUrl(code: String) = "$BASE/product/${Web.enc(code)}"
    fun searchUrl(query: String) = "$BASE/search/?query=${Web.enc(query)}&page=1"

    /** Null when [body] isn't an answer from the database. */
    fun parse(body: String): List<FigureCandidate>? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        // Sent both as true and as "true"
        if (!root.optString("success").equals("true", ignoreCase = true)) return null
        val items = root.optJSONArray("items")
        val products =
            if (items != null) (0 until items.length()).mapNotNull(items::optJSONObject)
            else listOf(root)
        // Searches have no categories to filter by, so likely figures are moved to the top instead
        return products.mapNotNull(::candidate).sortedByDescending {
            BarcodeDatabase.mentionsFigure("${it.name} ${it.description.orEmpty()}")
        }
    }

    private fun candidate(o: JSONObject): FigureCandidate? {
        val title = o.text("title") ?: o.text("alias") ?: o.text("description") ?: return null
        val parsed = TitleParser.parse(title, o.text("brand") ?: o.text("manufacturer"))
        return FigureCandidate(
            name = title,
            type = parsed.type,
            line = parsed.line,
            lineNumber = parsed.lineNumber,
            maker = parsed.maker,
            scale = parsed.scale,
            barcode = o.text("barcode"),
            description = o.text("description"),
            images = o.optJSONArray("images").strings().map(Web::https).distinct(),
            source = "UPCDatabase.org",
        )
    }
}
