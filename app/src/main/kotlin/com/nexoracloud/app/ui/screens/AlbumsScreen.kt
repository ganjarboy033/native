package com.nexoracloud.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.data.MediaItem
import com.nexoracloud.app.ui.components.EmptyState
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.MediaGrid
import com.nexoracloud.app.ui.components.MediaThumb
import com.nexoracloud.app.ui.components.staggerIn
import com.nexoracloud.app.ui.theme.Nx

@Composable
fun AlbumsScreen(
    media: List<MediaItem>,
    columns: Int,
    padding: PaddingValues,
    onOpen: (List<MediaItem>, Int) -> Unit,
) {
    val t = Nx.tokens
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val albums = remember(media) { media.groupBy { it.bucket }.entries.sortedByDescending { it.value.size } }
    BackHandler(enabled = selected != null) { selected = null }

    val current = selected
    if (media.isEmpty()) {
        EmptyState(Icons.Rounded.Collections, "Belum ada album", "Album otomatis dibuat dari folder di perangkat.")
    } else if (current != null) {
        val list = remember(media, current) { media.filter { it.bucket == current } }
        MediaGrid(list, columns, padding, onOpen = { onOpen(list, it) }, groupByDay = false)
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(albums, key = { _, e -> e.key }) { i, entry ->
                Column(Modifier.staggerIn(i)) {
                    GlassSurface(
                        Modifier.fillMaxWidth().aspectRatio(1f),
                        shape = RoundedCornerShape(t.radius),
                        onClick = { selected = entry.key },
                    ) {
                        MediaThumb(entry.value.first(), 360, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(t.radius)))
                    }
                    Text(
                        entry.key, color = t.palette.text, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        maxLines = 1, modifier = Modifier.padding(start = 6.dp, top = 8.dp),
                    )
                    Text("${entry.value.size} item", color = t.palette.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
