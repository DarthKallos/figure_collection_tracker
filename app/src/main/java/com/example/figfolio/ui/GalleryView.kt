package com.example.figfolio.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.figfolio.data.Figure
import com.example.figfolio.data.FigureStatus
import com.example.figfolio.data.lineLabel

/** Large pictures with the name and line underneath. Long-press to change the status. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryView(
    figures: List<Figure>,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(figures, key = { it.id }) { figure ->
            var menu by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(
                        onClickLabel = "Open",
                        onLongClickLabel = "Change status",
                        onClick = { onOpen(figure) },
                        onLongClick = { menu = true },
                    )
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.85f)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    FigurePicture(figure, Modifier.matchParentSize())
                    StatusMenu(menu, figure.status, { menu = false }) { menu = false; onStatus(figure, it) }
                }
                Column(Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 4.dp)) {
                    Text(
                        figure.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    figure.lineLabel()?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        StatusDot(figure.status)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            figure.status.label + if (figure.quantity > 1) " ×${figure.quantity}" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
