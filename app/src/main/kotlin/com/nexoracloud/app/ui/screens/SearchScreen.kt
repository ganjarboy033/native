package com.nexoracloud.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.data.MediaItem
import com.nexoracloud.app.ui.components.EmptyState
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.MediaGrid
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.theme.Nx

private enum class SearchFilter(val label: String) { ALL("Semua"), PHOTO("Foto"), VIDEO("Video") }

@Composable
fun SearchScreen(
    media: List<MediaItem>,
    columns: Int,
    padding: PaddingValues,
    onOpen: (List<MediaItem>, Int) -> Unit,
) {
    val t = Nx.tokens
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    val results = remember(media, query, filter) {
        media.filter {
            (query.isBlank() || it.name.contains(query, true) || it.bucket.contains(query, true)) &&
                when (filter) {
                    SearchFilter.ALL -> true
                    SearchFilter.PHOTO -> !it.isVideo
                    SearchFilter.VIDEO -> it.isVideo
                }
        }
    }

    Column(Modifier.statusBarsPadding()) {
        GlassSurface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), shape = CircleShape, strong = true) {
            TextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Cari nama berkas atau album", color = t.palette.muted) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = t.palette.muted) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = t.accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchFilter.entries.forEach { f ->
                val sel = f == filter
                Row(
                    Modifier.clip(CircleShape)
                        .background(if (sel) t.accent else t.palette.surface.copy(alpha = 0.7f))
                        .pressable { filter = f }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(f.label, color = if (sel) Color.White else t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        if (results.isEmpty()) {
            EmptyState(Icons.Rounded.Search, "Tidak ada hasil", "Coba kata kunci lain.")
        } else {
            MediaGrid(results, columns, padding, onOpen = { onOpen(results, it) })
        }
    }
}
