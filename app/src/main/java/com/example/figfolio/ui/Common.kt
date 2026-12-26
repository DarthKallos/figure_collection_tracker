package com.example.figfolio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiPeople
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.figfolio.data.Figure
import com.example.figfolio.data.FigureStatus
import com.example.figfolio.data.pictureModel

/** Status colors. White text on any of these is readable. */
fun FigureStatus.color(): Color = when (this) {
    FigureStatus.OWNED -> Color(0xFF2E7D4F)
    FigureStatus.PREORDERED -> Color(0xFF7A4FB5)
    FigureStatus.FOR_TRADE -> Color(0xFFB35900)
    FigureStatus.WANTED -> Color(0xFF1D6FC0)
}

private val placeholderPalette = listOf(
    Color(0xFF7FA6B5), Color(0xFFC98B7B), Color(0xFF8FAE8B), Color(0xFFA594BF),
    Color(0xFFC9A869), Color(0xFF8496B8), Color(0xFFBE8699), Color(0xFF7FB0A8),
)

fun placeholderColorFor(name: String): Color = placeholderPalette[(name.hashCode() and Int.MAX_VALUE) % placeholderPalette.size]

/** The figure's picture, standing at the bottom of its space, or a plain stand-in if there isn't one. */
@Composable
fun FigurePicture(figure: Figure, modifier: Modifier = Modifier, compact: Boolean = false) {
    PictureOrPlaceholder(figure.pictureModel(), figure.name, modifier, compact)
}

@Composable
fun PictureOrPlaceholder(source: Any?, name: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val model = rememberPictureModel(source)
    Box(modifier) {
        if (model == null) {
            PlaceholderPicture(name, compact)
        } else {
            SubcomposeAsyncImage(
                model = model,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomCenter,
                modifier = Modifier.fillMaxSize(),
                loading = { PlaceholderPicture(name, compact) },
                error = { PlaceholderPicture(name, compact) },
            )
        }
    }
}

/** A simple figure shape with the name on its base. */
@Composable
fun PlaceholderPicture(name: String, compact: Boolean = false) {
    val color = placeholderColorFor(name)
    val ink = Color(0xFF1F3038)
    Box(
        Modifier.fillMaxSize().drawBehind {
            // Keep the shape in proportion however wide the space is
            val h = size.height
            val w = minOf(size.width, h * 0.72f)
            val cx = size.width / 2
            val base = h * 0.3f
            val floor = h - base
            val head = w * 0.19f
            val headY = floor - h * 0.44f
            drawRoundRect(
                color,
                topLeft = Offset(cx - w * 0.2f, headY + head * 0.8f),
                size = Size(w * 0.4f, floor - headY - head * 0.8f + 2.dp.toPx()),
                cornerRadius = CornerRadius(w * 0.14f),
            )
            drawCircle(color, head, Offset(cx, headY))
            drawRoundRect(
                Color.White,
                topLeft = Offset(cx - size.width / 2, floor),
                size = Size(size.width, base),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (!compact) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.3f).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                Text(
                    name.ifBlank { "No picture" },
                    color = ink,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatusDot(status: FigureStatus, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(status.color()))
}

/** A small pill showing the status; tap to change. */
@Composable
fun StatusPill(status: FigureStatus, onChange: (FigureStatus) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(50),
            color = status.color().copy(alpha = 0.18f),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(status)
                Spacer(Modifier.width(6.dp))
                Text(status.label, style = MaterialTheme.typography.labelMedium)
            }
        }
        StatusMenu(open, status, onDismiss = { open = false }, onSelect = { open = false; onChange(it) })
    }
}

@Composable
fun StatusMenu(
    expanded: Boolean,
    current: FigureStatus,
    onDismiss: () -> Unit,
    onSelect: (FigureStatus) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        FigureStatus.entries.forEach { s ->
            DropdownMenuItem(
                text = { Text(s.label) },
                leadingIcon = { StatusDot(s, 10) },
                trailingIcon = if (s == current) ({ Icon(Icons.Default.Check, null) }) else null,
                onClick = { onSelect(s) },
            )
        }
    }
}

@Composable
fun EmptyState(title: String, message: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.EmojiPeople, null,
            Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
        )
        Spacer(Modifier.size(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.size(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
