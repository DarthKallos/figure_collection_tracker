package com.example.figfolio.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.File
import java.text.NumberFormat

enum class FigureStatus(val label: String) {
    OWNED("Owned"),
    PREORDERED("Preordered"),
    FOR_TRADE("For Trade"),
    WANTED("Wanted"),
}

/** Figures you have in hand. Preordered and wanted ones aren't on your shelf yet. */
val FigureStatus.inHand: Boolean
    get() = this == FigureStatus.OWNED || this == FigureStatus.FOR_TRADE

enum class BoxCondition(val label: String) {
    UNKNOWN("Not set"),
    SEALED("Sealed"),
    BOXED("Opened, with box"),
    LOOSE("Loose, no box"),
}

@Entity(tableName = "figures")
data class Figure(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val character: String = "",
    /** The show, game or film the character is from */
    val franchise: String? = null,
    /** What kind of figure it is, e.g. "Nendoroid", "amiibo", "Scale figure" */
    val type: String? = null,
    /** Product line, e.g. "Super Smash Bros. series", "POP! Animation" */
    val line: String? = null,
    /** Number within the line. Text, because some look like "1234-DX". */
    val lineNumber: String? = null,
    val maker: String? = null,
    /** e.g. "1/7" */
    val scale: String? = null,
    val barcode: String? = null,
    /** yyyy, yyyy-MM or yyyy-MM-dd */
    val releaseDate: String? = null,
    val condition: BoxCondition = BoxCondition.UNKNOWN,
    val quantity: Int = 1,
    val pricePaid: Double? = null,
    /** What one of these is worth now */
    val value: Double? = null,
    val description: String? = null,
    /** Web page with more about this figure */
    val infoUrl: String? = null,
    /** Picture found online */
    val imageUrl: String? = null,
    /** The photo the user took */
    val photoPath: String? = null,
    val useOwnPhoto: Boolean = false,
    val status: FigureStatus = FigureStatus.OWNED,
    /** Position used by the "Custom" sort */
    val customOrder: Int = 0,
    val notes: String = "",
    val dateAdded: Long = System.currentTimeMillis(),
)

/** What to show as the picture: the online image, or the user's own photo. */
fun Figure.pictureModel(): Any? = when {
    photoPath != null && (useOwnPhoto || imageUrl.isNullOrBlank()) && File(photoPath).exists() -> File(photoPath)
    !imageUrl.isNullOrBlank() -> imageUrl
    else -> null
}

/** "Nendoroid #1234", "Super Smash Bros. series", or null if there's no line or type. */
fun Figure.lineLabel(): String? {
    val name = line?.takeIf { it.isNotBlank() } ?: type?.takeIf { it.isNotBlank() }
    val number = lineNumber?.takeIf { it.isNotBlank() }?.let { "#$it" }
    return listOfNotNull(name, number).joinToString(" ").ifEmpty { null }
}

/** Total worth of the figures in hand, or null if no values have been entered. */
fun List<Figure>.totalValue(): Double? =
    filter { it.status.inHand }
        .mapNotNull { f -> f.value?.let { it * f.quantity } }
        .takeIf { it.isNotEmpty() }?.sum()

fun Double.money(): String = NumberFormat.getCurrencyInstance().format(this)

/** 24.0 -> "24", 24.5 -> "24.50": how a price looks in an edit field or spreadsheet. */
fun Double.plainPrice(): String =
    if (this % 1.0 == 0.0) toLong().toString() else String.format(java.util.Locale.US, "%.2f", this)
