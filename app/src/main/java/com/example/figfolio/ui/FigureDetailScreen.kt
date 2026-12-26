package com.example.figfolio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** Opens a figure already in the collection for editing. */
@Composable
fun FigureDetailScreen(vm: LibraryViewModel, figureId: Long, onBack: () -> Unit) {
    val figure by remember(figureId) { vm.figureFlow(figureId) }.collectAsState(initial = null)
    val suggestions by vm.suggestions.collectAsState()
    val b = figure
    if (b == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    FigureEditor(
        initial = b,
        isNew = false,
        suggestions = suggestions,
        onSave = { edited ->
            vm.update(edited)
            onBack()
        },
        onClose = onBack,
        onDelete = {
            vm.delete(b)
            onBack()
        },
    )
}
