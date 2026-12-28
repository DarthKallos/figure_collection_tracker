package com.example.figfolio.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.figfolio.data.Figure
import com.example.figfolio.data.PhotoFiles
import com.example.figfolio.data.TitleCase
import com.example.figfolio.lookup.FigureCandidate
import com.example.figfolio.lookup.FigureLookup
import com.example.figfolio.lookup.BoxScanner
import com.example.figfolio.lookup.PageReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ScanState {
    data object Idle : ScanState
    data class Working(val message: String) : ScanState
    data class Results(
        val candidates: List<FigureCandidate>,
        val barcode: String?,
        val message: String?,
        val more: More? = null,
        /** Different for each search, but the same while more results are added to it. */
        val searchId: Long = System.nanoTime(),
    ) : ScanState
}

/** The rest of a search that the database has more results for. */
data class More(
    val query: String,
    val next: Int,
    /** What's happening while results are loading, or null when nothing is. */
    val loading: String? = null,
    val problem: String? = null,
)

/** Adds newly loaded results after the ones already shown, whose positions must not change. */
internal fun List<FigureCandidate>.plusNew(more: List<FigureCandidate>): List<FigureCandidate> {
    fun FigureCandidate.id() = barcode ?: name
    val shown = mapTo(HashSet()) { it.id() }
    return this + more.filter { shown.add(it.id()) }
}

class ScanViewModel(
    private val app: Application,
    private val handle: SavedStateHandle,
) : AndroidViewModel(app) {

    val state = MutableStateFlow<ScanState>(ScanState.Idle)

    /** The figure being reviewed before it's saved. Nothing is in the database until Save. */
    val draft = MutableStateFlow<Figure?>(null)
    val query = MutableStateFlow("")
    private var job: Job? = null

    /** The photo for the figure being added (kept in app-private storage). */
    var photoPath: String?
        get() = handle["photoPath"]
        private set(value) { handle["photoPath"] = value }

    // Survives the app being killed while the camera app is open.
    private var pendingPath: String?
        get() = handle["pendingPath"]
        set(value) { handle["pendingPath"] = value }

    /** Creates a file for the camera app to write into and returns a shareable Uri for it. */
    fun preparePhoto(): Uri {
        val file = PhotoFiles.newFile(app)
        pendingPath = file.absolutePath
        return PhotoFiles.uriFor(app, file)
    }

    fun onPhotoTaken(success: Boolean) {
        val path = pendingPath ?: return
        pendingPath = null
        val file = File(path)
        if (!success || !file.exists() || file.length() == 0L) {
            file.delete()
            return
        }
        replacePhoto(path)
        analyze(Uri.fromFile(file))
    }

    fun onImagePicked(uri: Uri) {
        job?.cancel()
        job = viewModelScope.launch {
            state.value = ScanState.Working("Loading photo…")
            val file = withContext(Dispatchers.IO) { PhotoFiles.copyIn(app, uri) }
            if (file == null) {
                state.value = ScanState.Results(emptyList(), null, "Couldn't open that picture. Try another one.")
                return@launch
            }
            replacePhoto(file.absolutePath)
            analyze(Uri.fromFile(file))
        }
    }

    /** Result from the live barcode scanner. */
    fun onBarcodeScanned(raw: String) {
        val digits = raw.filter(Char::isDigit)
        // A barcode scan replaces any earlier photo, which belonged to a different attempt
        photoPath?.let { File(it).delete() }
        photoPath = null
        job?.cancel()
        job = viewModelScope.launch {
            query.value = digits
            lookUpBarcode(digits)
        }
    }

    fun search(text: String) {
        query.value = text
        if (text.isBlank()) return
        job?.cancel()
        job = viewModelScope.launch { runSearch(text) }
    }

    /** A page or some text shared from another app, usually a shop or database page in the browser. */
    fun onShared(text: String) {
        val link = PageReader.findLink(text)
        // Browsers often send the page title with the link. It's a good name if the page can't be read.
        sharedTitle = link?.let { text.replace(it, "").trim().lineSequence().firstOrNull()?.trim() }.orEmpty()
        search(link ?: text.trim())
    }

    private var sharedTitle = ""

    private fun analyze(uri: Uri) {
        job?.cancel()
        job = viewModelScope.launch {
            state.value = ScanState.Working("Reading the box…")
            val scan = runCatching { BoxScanner.scan(app, uri) }.getOrNull()
            if (scan == null) {
                state.value = ScanState.Results(emptyList(), null,
                    "Couldn't read that photo. If the app was just installed, the photo reader " +
                        "may still be downloading. Try again in a minute, or type the name.")
                return@launch
            }

            if (scan.barcode != null) {
                query.value = scan.barcode
                if (lookUpBarcode(scan.barcode, nextTry = scan.text)) return@launch
            }

            query.value = scan.text
            if (scan.text.isBlank()) {
                state.value = ScanState.Results(emptyList(), null,
                    "No text found in the photo. Type the name to search, or tap Manual. Your photo will be kept.")
                return@launch
            }
            runSearch(scan.text)
        }
    }

    /** Returns false only when nothing was found and [nextTry] should be searched instead. */
    private suspend fun lookUpBarcode(code: String, nextTry: String = ""): Boolean {
        state.value = ScanState.Working("Looking up barcode $code…")
        val result = FigureLookup.byBarcode(app, code, ::showWait)
        barcode = code
        if (result.candidates.isEmpty() && result.problem == null && nextTry.isNotBlank()) return false
        state.value = ScanState.Results(
            result.candidates, code,
            result.problem ?: if (result.candidates.isEmpty()) {
                "Barcode $code isn't in the database. That's common for figures sold in Japan. " +
                    "Search by name, or tap Manual and the barcode will be filled in."
            } else null,
        )
        return true
    }

    private fun showWait(seconds: Int) {
        state.value = ScanState.Working(
            "The free database allows a few searches at a time. Continuing in $seconds second${if (seconds == 1) "" else "s"}…"
        )
    }

    private suspend fun runSearch(text: String) {
        if (FigureLookup.isBarcode(text)) {
            lookUpBarcode(text.filter(Char::isDigit))
            return
        }
        val link = PageReader.findLink(text)
        state.value = ScanState.Working(if (link != null) "Reading the page…" else "Searching for “$text”…")
        val result = FigureLookup.search(app, text, ::showWait)
        state.value = ScanState.Results(
            result.candidates,
            null,
            result.problem ?: if (result.candidates.isEmpty() && result.next > 0) {
                "Nothing here looks like a figure yet. Show more, or try a more exact name."
            } else if (result.candidates.isEmpty()) {
                "No matches. Try just the character and line, like “Rem Nendoroid”."
            } else null,
            more = if (result.next > 0) More(text, result.next) else null,
        )
    }

    /** Adds the next results to the list, or keeps going until there are no more when [all] is true. */
    fun loadMore(all: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            do {
                val more = (state.value as? ScanState.Results)?.more ?: return@launch
                updateMore { it.copy(loading = "Loading more…", problem = null) }
                val result = FigureLookup.more(app, more.query, more.next) { seconds ->
                    updateMore { it.copy(loading = "The free database needs a pause. Continuing in $seconds s…") }
                }
                val shown = state.value as? ScanState.Results ?: return@launch
                state.value = shown.copy(
                    candidates = shown.candidates.plusNew(result.candidates),
                    message = if (result.candidates.isEmpty()) shown.message else null,
                    more = when {
                        result.problem != null -> more.copy(loading = null, problem = result.problem)
                        result.next > 0 -> More(more.query, result.next)
                        else -> null
                    },
                )
            } while (all && result.problem == null)
        }
    }

    fun stopLoading() {
        job?.cancel()
        updateMore { it.copy(loading = null) }
    }

    private fun updateMore(change: (More) -> More) {
        val shown = state.value as? ScanState.Results ?: return
        state.value = shown.copy(more = shown.more?.let(change))
    }

    /** The last barcode read, kept so a figure added by name or by hand still gets it. */
    private var barcode: String?
        get() = handle["barcode"]
        set(value) { handle["barcode"] = value }

    /** Opens the review screen for a search result, or a blank figure for manual entry. */
    fun openDraft(candidate: FigureCandidate?, titleCase: Boolean = false) {
        draft.value = if (candidate != null) {
            candidate.toFigure(titleCase).let {
                it.copy(barcode = it.barcode ?: barcode, photoPath = photoPath)
            }
        } else {
            val text = query.value.trim()
            val link = PageReader.findLink(text)
            Figure(
                name = when {
                    link != null -> sharedTitle
                    FigureLookup.isBarcode(text) -> ""
                    else -> text
                },
                barcode = barcode,
                infoUrl = link,
                photoPath = photoPath,
                useOwnPhoto = photoPath != null,
            )
        }
    }

    /** Back to the search results without saving. */
    fun closeDraft() { draft.value = null }

    private var saved = false

    /** Call once the figure has been added, so the photo is kept. */
    fun markSaved() { saved = true }

    /** Clean up the photo if the user backed out without adding a figure. */
    override fun onCleared() {
        if (!saved) photoPath?.let { File(it).delete() }
    }

    private fun replacePhoto(newPath: String) {
        photoPath?.takeIf { it != newPath }?.let { File(it).delete() }
        photoPath = newPath
    }
}

fun FigureCandidate.toFigure(titleCase: Boolean = false) = Figure(
    name = if (titleCase) TitleCase.apply(name).ifEmpty { name } else name,
    character = character,
    franchise = franchise,
    type = type,
    line = line,
    lineNumber = lineNumber,
    maker = maker,
    scale = scale,
    barcode = barcode,
    releaseDate = releaseDate,
    description = description,
    infoUrl = infoUrl,
    imageUrl = images.firstOrNull(),
)
