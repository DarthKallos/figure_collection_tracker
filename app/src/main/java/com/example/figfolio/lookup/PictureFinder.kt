package com.example.figfolio.lookup

import android.content.Context
import com.example.figfolio.data.Figure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds other pictures of a figure, so the user can pick the one that matches theirs. */
object PictureFinder {

    suspend fun find(context: Context, figure: Figure): List<String> = withContext(Dispatchers.IO) {
        val amiibo =
            if (figure.type.equals("amiibo", ignoreCase = true)) {
                AmiiboCatalog.search(AmiiboCatalog.all(context), figure.character.ifBlank { figure.name.substringBefore(" - ") })
            } else emptyList()
        val byBarcode = figure.barcode?.takeIf { it.isNotBlank() }
            ?.let { BarcodeDatabase.byBarcode(it).candidates }.orEmpty()
        // The page this figure came from often has more angles
        val fromPage = figure.infoUrl?.let(PageReader::findLink)
            ?.let { PageReader.read(it).candidates }.orEmpty()
        val exact = (byBarcode + fromPage + amiibo).flatMap { it.images }
        // Only search by name when nothing better turned up, because searches are limited each day
        val images = exact.ifEmpty {
            if (figure.name.isBlank()) emptyList()
            else BarcodeDatabase.byName(figure.name).candidates.flatMap { it.images }
        }
        images.distinct().take(48)
    }
}
