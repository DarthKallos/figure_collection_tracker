package com.example.figfolio.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.figfolio.data.Figure
import com.example.figfolio.data.FigureStatus
import com.example.figfolio.data.lineLabel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun FigureListView(
    figures: List<Figure>,
    sort: SortMode,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
    onReorder: (List<Figure>) -> Unit,
) {
    if (sort == SortMode.CUSTOM) {
        ReorderableFigureList(figures, onOpen, onStatus, onReorder)
    } else {
        GroupedFigureList(figures, sort, onOpen, onStatus)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupedFigureList(
    figures: List<Figure>,
    sort: SortMode,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
) {
    val groups = remember(figures, sort) { groupFigures(figures, sort) }
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        groups.forEach { (label, items) ->
            if (label != null) {
                stickyHeader(key = "header-${label.lowercase()}") { SectionHeader(label, items.size) }
            }
            items(items, key = { it.id }) { figure ->
                FigureRow(figure, onOpen, onStatus)
            }
        }
    }
}

@Composable
private fun ReorderableFigureList(
    figures: List<Figure>,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
    onReorder: (List<Figure>) -> Unit,
) {
    // Local copy so dragging is instant; saved to the database when the drag ends.
    val items = remember(figures) { mutableStateOf(figures) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val list = items.value.toMutableList()
        val fromIdx = list.indexOfFirst { it.id == from.key }
        val toIdx = list.indexOfFirst { it.id == to.key }
        if (fromIdx >= 0 && toIdx >= 0) {
            list.add(toIdx, list.removeAt(fromIdx))
            items.value = list
        }
    }

    Column {
        Text(
            "Drag the ≡ handle to arrange your figures. Shelf view uses this order too.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
            items(items.value, key = { it.id }) { figure ->
                ReorderableItem(reorderState, key = figure.id) { isDragging ->
                    val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "drag")
                    Surface(shadowElevation = elevation) {
                        FigureRow(figure, onOpen, onStatus) {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(
                                    onDragStopped = { onReorder(items.value) }
                                ),
                            ) {
                                Icon(Icons.Default.DragHandle, contentDescription = "Reorder")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String, count: Int) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FigureRow(
    figure: Figure,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column {
        ListItem(
            modifier = Modifier.clickable { onOpen(figure) },
            leadingContent = {
                FigurePicture(figure, Modifier.size(width = 52.dp, height = 66.dp), compact = true)
            },
            headlineContent = {
                Text(figure.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val from = listOfNotNull(figure.franchise, figure.maker).filter { it.isNotBlank() }
                    if (from.isNotEmpty()) {
                        Text(from.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val line = listOfNotNull(figure.lineLabel(), if (figure.quantity > 1) "×${figure.quantity}" else null)
                    if (line.isNotEmpty()) {
                        Text(
                            line.joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(figure.status) { onStatus(figure, it) }
                    if (trailing != null) {
                        Spacer(Modifier.width(4.dp))
                        trailing()
                    }
                }
            },
        )
        HorizontalDivider(Modifier.padding(start = 84.dp), thickness = 0.5.dp)
    }
}
