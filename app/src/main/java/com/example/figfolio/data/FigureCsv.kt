package com.example.figfolio.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Turns figures into a spreadsheet (CSV) and back again, so an export doubles
 * as a backup. Also makes a plain-text list to share.
 */
object FigureCsv {

    private class Column(
        val title: String,
        val write: (Figure) -> String,
        val read: Figure.(String) -> Figure,
    )

    private fun dates() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val columns = listOf(
        Column("Name", { it.name }) { copy(name = it) },
        Column("Character", { it.character }) { copy(character = it) },
        Column("Franchise", { it.franchise.orEmpty() }) { copy(franchise = it) },
        Column("Type", { it.type.orEmpty() }) { copy(type = it) },
        Column("Line", { it.line.orEmpty() }) { copy(line = it) },
        Column("Line #", { it.lineNumber.orEmpty() }) { copy(lineNumber = it) },
        Column("Maker", { it.maker.orEmpty() }) { copy(maker = it) },
        Column("Scale", { it.scale.orEmpty() }) { copy(scale = it) },
        Column("Status", { it.status.label }) { v ->
            copy(status = FigureStatus.entries.firstOrNull { it.label.equals(v, true) } ?: FigureStatus.OWNED)
        },
        Column("Condition", { if (it.condition == BoxCondition.UNKNOWN) "" else it.condition.label }) { v ->
            copy(condition = BoxCondition.entries.firstOrNull { it.label.equals(v, true) } ?: BoxCondition.UNKNOWN)
        },
        Column("Quantity", { it.quantity.toString() }) { v -> copy(quantity = v.toIntOrNull()?.coerceAtLeast(1) ?: 1) },
        Column("Price Paid", { it.pricePaid?.plainPrice().orEmpty() }) { copy(pricePaid = parsePrice(it)) },
        Column("Value", { it.value?.plainPrice().orEmpty() }) { copy(value = parsePrice(it)) },
        Column("Release Date", { it.releaseDate.orEmpty() }) { copy(releaseDate = it) },
        Column("Barcode", { it.barcode.orEmpty() }) { copy(barcode = it) },
        Column("Notes", { it.notes }) { copy(notes = it) },
        Column("Description", { it.description.orEmpty() }) { copy(description = it) },
        Column("Info Page", { it.infoUrl.orEmpty() }) { copy(infoUrl = it) },
        Column("Picture", { it.imageUrl.orEmpty() }) { copy(imageUrl = it) },
        Column("Date Added", { dates().format(Date(it.dateAdded)) }) { v ->
            copy(dateAdded = runCatching { dates().parse(v)?.time }.getOrNull() ?: dateAdded)
        },
    )

    fun write(figures: List<Figure>): String {
        val rows = listOf(columns.map { it.title }) + figures.map { f -> columns.map { it.write(f) } }
        // Byte-order mark so Excel opens accented and Japanese characters correctly
        return "\uFEFF" + rows.joinToString("\r\n") { row -> row.joinToString(",") { escape(it) } } + "\r\n"
    }

    /** Reads an export back in. Columns can be in any order. Null if this isn't a figure list. */
    fun read(text: String): List<Figure>? {
        val rows = parse(text.removePrefix("\uFEFF"))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
        if ("name" !in header) return null
        val byIndex = header.map { title -> columns.firstOrNull { it.title.lowercase() == title } }

        return rows.drop(1).mapNotNull { row ->
            var figure = Figure(name = "")
            row.forEachIndexed { i, raw ->
                val value = unescapeFormula(raw).trim()
                val column = byIndex.getOrNull(i)
                if (column != null && value.isNotEmpty()) figure = column.read(figure, value)
            }
            figure.takeIf { it.name.isNotBlank() }
        }
    }

    fun text(figures: List<Figure>, listName: String): String = buildString {
        append(listName).append(" (").append(figures.size).append(if (figures.size == 1) " figure)" else " figures)")
        append("\n\n")
        figures.forEach { f ->
            append("• ").append(f.name)
            f.franchise?.takeIf { it.isNotBlank() }?.let { append(" from ").append(it) }
            listOfNotNull(f.lineLabel(), f.maker, f.condition.takeIf { it != BoxCondition.UNKNOWN }?.label)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .let { if (it.isNotEmpty()) append(" (").append(it).append(")") }
            if (f.quantity > 1) append(" ×").append(f.quantity)
            append('\n')
        }
    }

    private val formulaStarts = setOf('=', '+', '-', '@')

    private fun escape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        // Stop spreadsheet apps from treating text starting with = + - @ as a formula
        val safe = if (value.firstOrNull() in formulaStarts) "'$value" else value
        return if (needsQuotes || safe != value) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private fun unescapeFormula(value: String): String =
        if (value.length > 1 && value[0] == '\'' && value[1] in formulaStarts) value.drop(1) else value

    /** Splits CSV text into rows, handling quoted values that contain commas or line breaks. */
    private fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0

        fun endCell() { row.add(cell.toString()); cell.clear() }
        fun endRow() {
            endCell()
            if (row.any { it.isNotBlank() }) rows.add(row)
            row = mutableListOf()
        }

        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' -> quoted = true
                c == ',' -> endCell()
                c == '\n' -> endRow()
                c == '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}

/** Reads "24.99", "$1,299.00" or "24,99". Null if there's no number in it. */
fun parsePrice(text: String): Double? {
    var s = text.filter { it.isDigit() || it == '.' || it == ',' }
    val lastComma = s.lastIndexOf(',')
    val lastDot = s.lastIndexOf('.')
    // A comma is a decimal point only when it's the last separator with 1 or 2 digits after it
    s = if (lastComma > lastDot && s.length - lastComma - 1 in 1..2) {
        s.replace(".", "").replace(',', '.')
    } else {
        s.replace(",", "")
    }
    return s.toDoubleOrNull()
}
