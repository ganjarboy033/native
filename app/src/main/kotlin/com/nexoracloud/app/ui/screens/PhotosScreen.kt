package com.nexoracloud.app.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nexoracloud.app.data.MediaItem
import com.nexoracloud.app.ui.components.EmptyState
import com.nexoracloud.app.ui.components.MediaGrid

@Composable
fun PhotosScreen(
    media: List<MediaItem>,
    hasAccess: Boolean,
    loading: Boolean,
    columns: Int,
    gridState: LazyGridState,
    padding: PaddingValues,
    onRequestAccess: () -> Unit,
    onOpen: (List<MediaItem>, Int) -> Unit,
    selected: Set<Long> = emptySet(),
    onLongPress: ((MediaItem) -> Unit)? = null,
    onToggle: ((MediaItem) -> Unit)? = null,
) {
    when {
        !hasAccess -> EmptyState(
            Icons.Rounded.PhotoLibrary, "Izinkan akses media",
            "Nexora butuh izin membaca foto & video perangkat untuk menampilkan galeri dan mencadangkannya ke cloud.",
            "Izinkan akses", onRequestAccess,
        )
        media.isEmpty() && !loading -> EmptyState(
            Icons.Rounded.PhotoLibrary, "Belum ada foto", "Foto dan video di perangkat akan muncul di sini.",
        )
        else -> MediaGrid(
            items = media,
            columns = columns,
            contentPadding = padding,
            state = gridState,
            modifier = Modifier,
            onOpen = { onOpen(media, it) },
            selected = selected,
            onLongPress = onLongPress,
            onToggle = onToggle,
        )
    }
}
