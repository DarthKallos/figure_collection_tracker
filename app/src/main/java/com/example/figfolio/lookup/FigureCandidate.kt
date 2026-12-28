package com.example.figfolio.lookup

/** One possible match for the figure being added. */
data class FigureCandidate(
    val name: String,
    val character: String = "",
    val franchise: String? = null,
    val type: String? = null,
    val line: String? = null,
    val lineNumber: String? = null,
    val maker: String? = null,
    val scale: String? = null,
    val barcode: String? = null,
    val releaseDate: String? = null,
    val description: String? = null,
    val infoUrl: String? = null,
    /** Pictures found online, best first */
    val images: List<String> = emptyList(),
    val source: String,
)

/**
 * Search results, plus a note for the user when something went wrong or a limit was hit.
 * The database sends a few at a time: [next] is where the rest continue, or 0 when that's all.
 */
data class LookupResult(
    val candidates: List<FigureCandidate>,
    val problem: String? = null,
    val next: Int = 0,
)
