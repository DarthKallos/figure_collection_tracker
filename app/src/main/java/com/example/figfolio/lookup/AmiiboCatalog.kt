package com.example.figfolio.lookup

import android.content.Context
import org.json.JSONArray

/**
 * Every amiibo figure (not cards), stored in the app so it works offline and has no limit.
 * The list comes from the AmiiboAPI project (MIT license, see assets/amiibo-LICENSE.txt).
 */
object AmiiboCatalog {

    @Volatile private var cached: List<FigureCandidate>? = null

    fun all(context: Context): List<FigureCandidate> = cached ?: synchronized(this) {
        cached ?: parse(context.assets.open("amiibo.json").bufferedReader().use { it.readText() }).also { cached = it }
    }

    fun parse(json: String): List<FigureCandidate> {
        val items = JSONArray(json)
        return (0 until items.length()).map { i ->
            val o = items.getJSONObject(i)
            val series = o.getString("s")
            FigureCandidate(
                name = "${o.getString("n")} - $series",
                character = o.getString("c"),
                franchise = o.getString("g").ifBlank { null },
                type = "amiibo",
                line = "$series series",
                maker = "Nintendo",
                releaseDate = o.optString("r").takeIf { it.isNotBlank() && it != "null" },
                images = listOf("https://raw.githubusercontent.com/N3evin/AmiiboAPI/master/images/icon_${o.getString("i")}.png"),
                source = "amiibo list",
            )
        }
    }

    private val filler = setOf("amiibo", "nintendo", "figure", "figures", "series", "the", "and", "of", "new", "japan", "import")

    /** amiibo matching every meaningful word of the query, closest names first. */
    fun search(catalog: List<FigureCandidate>, query: String): List<FigureCandidate> {
        val words = words(query).filter { it !in filler }.distinct()
        if (words.isEmpty()) return emptyList()
        return catalog.mapNotNull { c ->
            val name = words(c.name.substringBeforeLast(" - ") + " " + c.character)
            val rest = words("${c.franchise.orEmpty()} ${c.line.orEmpty()}")
            val inName = words.count { it in name }
            val known = words.count { it in name || it in rest }
            // At least one word must be the character; the rest can describe the game or series
            if (inName == 0 || known < words.size) null else c to inName * 10 - name.distinct().size
        }.sortedByDescending { it.second }.map { it.first }
    }

    private fun words(s: String): List<String> =
        s.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }
}
