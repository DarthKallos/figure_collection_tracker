package com.example.figfolio.lookup

import android.content.Context
import com.example.figfolio.data.Figure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds other pictures of a figure, so the user can pick the one that matches theirs. */
object PictureFinder {

    /** [problem] says why there may be more pictures than were found. */
    class Found(val images: List<String>, val problem: String? = null)

    suspend fun find(context: Context, figure: Figure): Found = withContext(Dispatchers.IO) {
        val amiibo =
            if (figure.type.equals("amiibo", ignoreCase = true)) {
                AmiiboCatalog.search(AmiiboCatalog.all(context), figure.character.ifBlank { figure.name.substringBefore(" - ") })
            } else emptyList()
        val products = ProductSearch.get(context)
        val byBarcode = figure.barcode?.takeIf { it.isNotBlank() }?.let { products.byBarcode(it) }
        // The page this figure came from often has more angles
        val fromPage = figure.infoUrl?.let(PageReader::findLink)
            ?.let { PageReader.read(it).candidates }.orEmpty()
        val exact = (byBarcode?.candidates.orEmpty() + fromPage + amiibo).flatMap { it.images }
        // Only search by name when nothing better turned up, because searches are limited each day
        val byName =
            if (exact.isNotEmpty() || figure.name.isBlank()) null
            else products.byName(figure.name)
        Found(
            images = exact.ifEmpty { byName?.candidates.orEmpty().flatMap { it.images } }.distinct().take(48),
            problem = byName?.problem ?: byBarcode?.problem,
        )
    }
}
