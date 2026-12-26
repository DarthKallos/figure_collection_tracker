package com.example.figfolio.ui

import com.example.figfolio.data.Figure

enum class SortMode(val label: String) {
    NAME("Name"),
    FRANCHISE("Franchise"),
    LINE("Line"),
    MAKER("Maker"),
    CUSTOM("Custom"),
}

enum class ViewMode { LIST, SHELF, GALLERY }

private val leadingArticle = Regex("""^(the|a|an)\s+""", RegexOption.IGNORE_CASE)
private const val LAST = "\uFFFF"

/** "The Legend of Zelda" sorts under L. */
fun nameKey(name: String): String = name.trim().replace(leadingArticle, "").lowercase()

private fun String?.keyOrLast(): String = this?.takeIf { it.isNotBlank() }?.let(::nameKey) ?: LAST

/** The product line, or the type of figure when no line is set. */
fun Figure.lineOrType(): String? = line?.takeIf { it.isNotBlank() } ?: type?.takeIf { it.isNotBlank() }

/** "1234-DX" -> 1234, so numbers sort in counting order. */
private fun Figure.lineNumberKey(): Int =
    lineNumber?.dropWhile { !it.isDigit() }?.takeWhile(Char::isDigit)?.toIntOrNull() ?: Int.MAX_VALUE

fun comparatorFor(sort: SortMode): Comparator<Figure> = when (sort) {
    SortMode.NAME -> compareBy<Figure>({ nameKey(it.name) }, { it.lineOrType().keyOrLast() })
    SortMode.FRANCHISE -> compareBy<Figure>(
        { it.franchise.keyOrLast() },
        { it.character.keyOrLast() },
        { nameKey(it.name) },
    )
    SortMode.LINE -> compareBy<Figure>(
        { it.lineOrType().keyOrLast() },
        { it.lineNumberKey() },
        { it.lineNumber.orEmpty() },
        { nameKey(it.name) },
    )
    SortMode.MAKER -> compareBy<Figure>({ it.maker.keyOrLast() }, { it.lineOrType().keyOrLast() }, { nameKey(it.name) })
    SortMode.CUSTOM -> compareBy<Figure>({ it.customOrder }, { it.dateAdded })
}

/** Section header used in the list (and shelf labels in Shelf view). */
fun groupLabel(figure: Figure, sort: SortMode): String? = when (sort) {
    SortMode.NAME -> nameKey(figure.name).firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"
    SortMode.FRANCHISE -> figure.franchise?.trim()?.ifEmpty { null } ?: "No franchise"
    SortMode.LINE -> figure.lineOrType()?.trim() ?: "No line"
    SortMode.MAKER -> figure.maker?.trim()?.ifEmpty { null } ?: "Unknown maker"
    SortMode.CUSTOM -> null
}

/** Groups figures under their labels, treating "Pokemon" and "pokemon" as the same. */
fun groupFigures(figures: List<Figure>, sort: SortMode): List<Pair<String?, List<Figure>>> =
    figures.groupBy { groupLabel(it, sort)?.lowercase() }.values.map { groupLabel(it.first(), sort) to it }
