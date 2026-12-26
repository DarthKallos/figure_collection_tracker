package com.example.figfolio.lookup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Finds a figure from a barcode, a name or a web page. There is no free, open database
 * of every figure, so this combines a built-in list of amiibo, a general product
 * database for anything with a barcode, and pages the user shares.
 */
object FigureLookup {

    suspend fun byBarcode(code: String): LookupResult = withContext(Dispatchers.IO) {
        val result = BarcodeDatabase.byBarcode(code)
        // Keep the number that was scanned, not the database's version of it
        result.copy(candidates = result.candidates.map { it.copy(barcode = code) })
    }

    suspend fun search(context: Context, query: String): LookupResult = withContext(Dispatchers.IO) {
        PageReader.findLink(query)?.let { return@withContext PageReader.read(it) }

        val amiibo = AmiiboCatalog.search(AmiiboCatalog.all(context), query)
        // Searches by name are limited each day, so don't spend one when the answer is already here
        if (amiibo.isNotEmpty() && query.contains("amiibo", ignoreCase = true)) {
            return@withContext LookupResult(amiibo.take(40))
        }
        val products = BarcodeDatabase.byName(query)
        // Shop listings first: for most names the amiibo are the long shot
        LookupResult(products.candidates + amiibo.take(12), products.problem)
    }

    /** True for text that is only a barcode number (UPC or EAN/JAN). */
    fun isBarcode(text: String): Boolean {
        val t = text.trim()
        val digits = t.count(Char::isDigit)
        return digits in setOf(8, 12, 13, 14) && t.all { it.isDigit() || it == ' ' || it == '-' }
    }
}
