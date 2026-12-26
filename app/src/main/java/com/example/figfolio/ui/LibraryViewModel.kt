package com.example.figfolio.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.figfolio.data.AppDatabase
import android.net.Uri
import com.example.figfolio.data.Figure
import com.example.figfolio.data.FigureCsv
import com.example.figfolio.data.TitleCase
import com.example.figfolio.data.FigureStatus
import com.example.figfolio.lookup.ProductSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ImportResult(val added: Int, val skipped: Int)

/** A name already used in the collection, and how many figures use it. */
data class Choice(val name: String, val count: Int)

data class Suggestions(
    val franchises: List<Choice> = emptyList(),
    val lines: List<Choice> = emptyList(),
    val makers: List<Choice> = emptyList(),
)

class LibraryViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).figureDao()
    private val prefs = app.getSharedPreferences(ProductSearch.PREFS, Context.MODE_PRIVATE)

    private val _sort = MutableStateFlow(enumPref("sort", SortMode.NAME))
    val sort: StateFlow<SortMode> = _sort

    private val _view = MutableStateFlow(enumPref("view", ViewMode.SHELF))
    val view: StateFlow<ViewMode> = _view

    private val _filter = MutableStateFlow<FigureStatus?>(null)
    val filter: StateFlow<FigureStatus?> = _filter

    // ---- Settings ----------------------------------------------------------

    private val _shelfColumns = MutableStateFlow(prefs.getInt("shelf_columns", 3).coerceIn(2, 5))
    /** How many figures stand side by side on each shelf (2–5). */
    val shelfColumns: StateFlow<Int> = _shelfColumns

    private val _titleCase = MutableStateFlow(prefs.getBoolean("title_case", false))
    /** Automatically convert figure names to Title Case when saving. */
    val titleCase: StateFlow<Boolean> = _titleCase

    private val _cutOut = MutableStateFlow(prefs.getBoolean("cut_out", true))
    /** Remove plain white backgrounds from pictures. */
    val cutOut: StateFlow<Boolean> = _cutOut

    fun setShelfColumns(n: Int) {
        val v = n.coerceIn(2, 5)
        if (v == _shelfColumns.value) return
        _shelfColumns.value = v
        prefs.edit().putInt("shelf_columns", v).apply()
    }

    fun setTitleCase(on: Boolean) {
        _titleCase.value = on
        prefs.edit().putBoolean("title_case", on).apply()
    }

    fun setCutOut(on: Boolean) {
        _cutOut.value = on
        prefs.edit().putBoolean("cut_out", on).apply()
    }

    private val _backupKey = MutableStateFlow(prefs.getString(ProductSearch.KEY_PREF, "").orEmpty())
    /** The user's own UPCDatabase.org key, or blank to leave that database out. */
    val backupKey: StateFlow<String> = _backupKey

    /** Saves [key] if it works. Returns what went wrong, or null. */
    suspend fun setBackupKey(key: String): String? {
        val k = key.trim()
        if (k.isNotEmpty()) ProductSearch.checkFallbackKey(k)?.let { return it }
        _backupKey.value = k
        prefs.edit().putString(ProductSearch.KEY_PREF, k).apply()
        return null
    }

    /** Converts every name in the collection to Title Case. Returns how many changed. */
    suspend fun applyTitleCaseToAll(): Int {
        val changed = dao.getAll().mapNotNull { b ->
            val t = TitleCase.apply(b.name)
            if (t.isNotEmpty() && t != b.name) b.copy(name = t) else null
        }
        if (changed.isNotEmpty()) dao.updateAll(changed)
        return changed.size
    }

    private fun Figure.withTitleCase(): Figure =
        if (_titleCase.value) copy(name = TitleCase.apply(name).ifEmpty { name }) else this

    // ---- Export --------------------------------------------------------------

    /** Figures for an export, in the current sort order. null = whole collection. */
    suspend fun figuresForExport(status: FigureStatus?): List<Figure> =
        dao.getAll()
            .filter { status == null || it.status == status }
            .sortedWith(comparatorFor(_sort.value))

    suspend fun writeCsv(uri: Uri, status: FigureStatus?): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = FigureCsv.write(figuresForExport(status))
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: return@withContext false
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Adds the figures from an exported CSV, skipping ones already here. Null if the file isn't a figure list. */
    suspend fun importCsv(uri: Uri): ImportResult? = withContext(Dispatchers.IO) {
        val text = runCatching {
            getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull() ?: return@withContext null
        val incoming = FigureCsv.read(text) ?: return@withContext null
        val have = dao.getAll().map { it.sameAs() }.toMutableSet()
        val fresh = incoming.filter { have.add(it.sameAs()) }
        val start = dao.nextOrder()
        dao.insertAll(fresh.mapIndexed { i, f -> f.copy(customOrder = start + i) })
        ImportResult(added = fresh.size, skipped = incoming.size - fresh.size)
    }

    /** Two entries with all of these in common are treated as the same figure when importing. */
    private fun Figure.sameAs() =
        listOf(name, line.orEmpty(), lineNumber.orEmpty(), barcode.orEmpty(), status.label, condition.label)
            .map { it.trim().lowercase() }

    // ---- Browsing -------------------------------------------------------------

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    /** null until the database has loaded (avoids flashing the empty state). */
    val allFigures: StateFlow<List<Figure>?> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Filtered, searched and sorted figures to display. */
    val figures: StateFlow<List<Figure>?> =
        combine(allFigures, _sort, _filter, _query) { all, sort, filter, q ->
            all?.asSequence()
                ?.filter { filter == null || it.status == filter }
                ?.filter { q.isBlank() || it.matches(q.trim()) }
                ?.sortedWith(comparatorFor(sort))
                ?.toList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setSort(mode: SortMode) {
        _sort.value = mode
        prefs.edit().putString("sort", mode.name).apply()
    }

    fun setView(mode: ViewMode) {
        _view.value = mode
        prefs.edit().putString("view", mode.name).apply()
    }

    fun setFilter(status: FigureStatus?) { _filter.value = status }
    fun setQuery(q: String) { _query.value = q }

    /** Names already used in the collection, offered as choices when editing a figure. */
    val suggestions: StateFlow<Suggestions> = allFigures.map { all ->
        val figures = all.orEmpty()
        Suggestions(
            franchises = choices(figures.map { it.franchise }),
            lines = choices(figures.map { it.line }),
            makers = choices(figures.map { it.maker }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Suggestions())

    private fun choices(values: List<String?>): List<Choice> =
        values.mapNotNull { it?.trim()?.ifEmpty { null } }
            .groupBy { it.lowercase() }
            // use the most common spelling
            .map { (_, same) -> Choice(same.groupingBy { it }.eachCount().maxBy { it.value }.key, same.size) }
            .sortedBy { nameKey(it.name) }

    fun figureFlow(id: Long): Flow<Figure?> = dao.observe(id)

    fun setStatus(figure: Figure, status: FigureStatus) = viewModelScope.launch {
        dao.update(figure.copy(status = status))
    }

    fun update(figure: Figure) = viewModelScope.launch { dao.update(figure.withTitleCase()) }

    fun delete(figure: Figure) = viewModelScope.launch {
        dao.delete(figure)
        figure.photoPath?.let { withContext(Dispatchers.IO) { File(it).delete() } }
    }

    /** Adds a figure the user has reviewed and saved. Returns its id. */
    suspend fun insertNew(figure: Figure): Long =
        dao.insert(
            figure.withTitleCase().copy(id = 0, customOrder = dao.nextOrder(), dateAdded = System.currentTimeMillis())
        )

    /** Adds several search results at once, in the order given. */
    suspend fun insertAllNew(figures: List<Figure>) {
        val start = dao.nextOrder()
        val now = System.currentTimeMillis()
        dao.insertAll(figures.mapIndexed { i, f ->
            f.withTitleCase().copy(id = 0, customOrder = start + i, dateAdded = now)
        })
    }

    /**
     * Saves a drag-and-drop arrangement. Works even when a filter is active:
     * the moved figures swap among the positions they already occupied, so figures
     * hidden by the filter keep their place.
     */
    fun saveCustomOrder(reordered: List<Figure>) = viewModelScope.launch {
        var slots = reordered.map { it.customOrder }.sorted()
        if (slots.toSet().size != slots.size) slots = reordered.indices.toList()
        val changed = reordered.mapIndexedNotNull { i, b ->
            if (b.customOrder != slots[i]) b.copy(customOrder = slots[i]) else null
        }
        if (changed.isNotEmpty()) dao.updateAll(changed)
    }

    /** Every word of the search must appear somewhere in the figure's details. */
    private fun Figure.matches(q: String): Boolean {
        val details = listOfNotNull(name, character, franchise, type, line, lineNumber, maker, scale, barcode, notes)
            .joinToString(" ")
        return q.split(" ").filter { it.isNotBlank() }.all { details.contains(it, ignoreCase = true) }
    }

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        prefs.getString(key, null)?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
}
