package com.example.figfolio.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.figfolio.data.Figure
import com.example.figfolio.data.FigureStatus
import com.example.figfolio.data.inHand

private data class Shelf(val label: String?, val figures: List<Figure>)

// A lit display cabinet: pale back panel, glass shelves
private val panelLit = Color(0xFFDDE6EC)
private val panelDim = Color(0xFFAFBFCA)
private val glassTop = Color(0xFFF4FBFC)
private val glassEdge = Color(0xFF6FA3A6)
/** Room above each figure for its status tag. */
private val tagSpace = 20.dp
private val labelInk = Color(0xFF1F3038)

/**
 * Figures stand on glass shelves in a display cabinet. When sorted by franchise, line or
 * maker, each group starts a new shelf with a small label.
 * Tap a figure to open it; long-press to change its status.
 */
@Composable
fun ShelfView(
    figures: List<Figure>,
    sort: SortMode,
    columns: Int,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(panelDim)) {
        val sidePad = 14.dp
        val gap = 8.dp
        val perRow = columns.coerceIn(2, 5)
        val slotWidth = (maxWidth - sidePad * 2 - gap * (perRow - 1)) / perRow

        val shelves = remember(figures, sort, perRow) {
            val labelled = sort == SortMode.FRANCHISE || sort == SortMode.LINE || sort == SortMode.MAKER
            val groups = if (labelled) groupFigures(figures, sort) else listOf(null to figures)
            groups.flatMap { (label, group) ->
                group.chunked(perRow).mapIndexed { i, row -> Shelf(if (i == 0) label else null, row) }
            }
        }

        LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
            items(shelves) { shelf -> ShelfRow(shelf, slotWidth, gap, sidePad, onOpen, onStatus) }
        }
    }
}

@Composable
private fun ShelfRow(
    shelf: Shelf,
    slotWidth: Dp,
    gap: Dp,
    sidePad: Dp,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(panelLit, panelDim)))) {
        Spacer(Modifier.height(10.dp))
        shelf.label?.let { ShelfLabel(it, Modifier.padding(start = sidePad, bottom = 6.dp)) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = sidePad),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.Bottom,
        ) {
            shelf.figures.forEach { figure ->
                ShelfFigure(figure, Modifier.width(slotWidth).height(slotWidth * 1.4f + tagSpace), onOpen, onStatus)
            }
        }
        GlassShelf()
    }
}

/** A sheet of glass seen from slightly above, with its green edge. */
@Composable
private fun GlassShelf() {
    Box(Modifier.fillMaxWidth().height(7.dp).background(Brush.verticalGradient(listOf(glassTop.copy(alpha = 0.5f), glassTop))))
    Box(Modifier.fillMaxWidth().height(4.dp).background(glassEdge))
    Box(
        Modifier.fillMaxWidth().height(7.dp).background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent))
        )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfFigure(
    figure: Figure,
    modifier: Modifier,
    onOpen: (Figure) -> Unit,
    onStatus: (Figure, FigureStatus) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box(
        modifier
            .semantics { contentDescription = "${figure.name}, ${figure.status.label}" }
            .combinedClickable(
                onClickLabel = "Open",
                onLongClickLabel = "Change status",
                onClick = { onOpen(figure) },
                onLongClick = { menu = true },
            )
    ) {
        // Figures that aren't here yet appear faded
        FigurePicture(
            figure,
            Modifier
                .fillMaxSize()
                .padding(top = tagSpace)
                .drawBehind {
                    // soft shadow where it stands
                    val sw = size.width * 0.8f
                    val sh = 8.dp.toPx()
                    drawOval(
                        Color.Black.copy(alpha = 0.16f),
                        topLeft = Offset((size.width - sw) / 2, size.height - sh / 2),
                        size = Size(sw, sh),
                    )
                }
                .alpha(if (figure.status.inHand) 1f else 0.45f),
        )

        if (figure.quantity > 1) {
            Text(
                "×${figure.quantity}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 4.dp)
                    .background(labelInk, RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        if (figure.status != FigureStatus.OWNED) {
            Text(
                figure.status.label,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(figure.status.color(), RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }

        StatusMenu(menu, figure.status, onDismiss = { menu = false }, onSelect = { menu = false; onStatus(figure, it) })
    }
}

@Composable
private fun ShelfLabel(text: String, modifier: Modifier = Modifier) {
    Surface(color = Color.White, shape = RoundedCornerShape(2.dp), shadowElevation = 1.dp, modifier = modifier) {
        Text(
            text,
            color = labelInk,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
