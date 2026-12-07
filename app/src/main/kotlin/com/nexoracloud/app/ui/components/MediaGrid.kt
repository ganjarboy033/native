@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nexoracloud.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.data.MediaItem
import com.nexoracloud.app.ui.theme.Nx
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface GridRow {
    val key: String
    data class Header(val label: String) : GridRow { override val key = "h:$label" }
    data class Cell(val item: MediaItem, val index: Int) : GridRow { override val key = "m:${item.id}" }
}

private fun dayLabel(ms: Long): String {
    val zone = ZoneId.systemDefault()
    val d = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (d) {
        today -> "Hari ini"
        today.minusDays(1) -> "Kemarin"
        else -> d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("id")))
    }
}

/** Grid media ala Google Foto: header per hari, sel kotak, animasi muncul berurutan. */
@Composable
fun MediaGrid(
    items: List<MediaItem>,
    columns: Int,
    contentPadding: PaddingValues,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    groupByDay: Boolean = true,
    selected: Set<Long> = emptySet(),
    onLongPress: ((MediaItem) -> Unit)? = null,
    onToggle: ((MediaItem) -> Unit)? = null,
) {
    val rows = remember(items, groupByDay) {
        val list = ArrayList<GridRow>(items.size + 16)
        var last = ""
        items.forEachIndexed { i, m ->
            if (groupByDay) {
                val label = dayLabel(m.dateMs)
                if (label != last) { list += GridRow.Header(label); last = label }
            }
            list += GridRow.Cell(m, i)
        }
        list
    }
    val t = Nx.tokens
    val thumbPx = (1080 / columns).coerceIn(160, 540)

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items(
            items = rows,
            key = { it.key },
            span = { row -> if (row is GridRow.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
            contentType = { if (it is GridRow.Header) 0 else 1 },
        ) { row ->
            when (row) {
                is GridRow.Header -> Text(
                    row.label,
                    color = t.palette.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 14.dp, bottom = 6.dp),
                )
                is GridRow.Cell -> {
                    val isSel = row.item.id in selected
                    val inSelectionMode = selected.isNotEmpty()
                    val sc by animateFloatAsState(if (isSel) 0.86f else 1f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "sel")
                    val shape = RoundedCornerShape(if (columns >= 4) 6.dp else 12.dp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .staggerIn(row.index % 18)
                            .graphicsLayer { scaleX = sc; scaleY = sc }
                            .clip(shape)
                            .then(if (isSel) Modifier.border(3.dp, t.accent, shape) else Modifier)
                            .combinedClickable(
                                onClick = {
                                    if (inSelectionMode && onToggle != null) onToggle(row.item) else onOpen(row.index)
                                },
                                onLongClick = { onLongPress?.invoke(row.item) },
                            ),
                    ) {
                        MediaThumb(row.item, thumbPx, Modifier.fillMaxWidth().aspectRatio(1f))
                        if (row.item.isVideo) {
                            Box(
                                Modifier.align(Alignment.BottomStart).padding(6.dp).size(24.dp)
                                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                        }
                        if (inSelectionMode) {
                            Box(
                                Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(CircleShape)
                                    .background(if (isSel) t.accent else Color.Black.copy(alpha = 0.35f))
                                    .border(1.5.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (isSel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        }
    }
}
