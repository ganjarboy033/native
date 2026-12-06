package com.nexoracloud.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexoracloud.app.data.MediaItem
import com.nexoracloud.app.data.NexoraViewModel
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.hasMediaAccess
import com.nexoracloud.app.data.mediaPermissions
import com.nexoracloud.app.ui.components.FloatingNav
import com.nexoracloud.app.ui.components.GlassTopBar
import com.nexoracloud.app.ui.components.MeshBackground
import com.nexoracloud.app.ui.components.Tab
import com.nexoracloud.app.ui.screens.AlbumsScreen
import com.nexoracloud.app.ui.screens.AppearanceScreen
import com.nexoracloud.app.ui.screens.MediaViewer
import com.nexoracloud.app.ui.screens.PhotosScreen
import com.nexoracloud.app.ui.screens.SafeScreen
import com.nexoracloud.app.ui.screens.SearchScreen
import com.nexoracloud.app.ui.screens.SettingsScreen
import com.nexoracloud.app.ui.theme.MotionLevel
import com.nexoracloud.app.ui.theme.Nx

private data class ViewerState(val items: List<MediaItem>, val index: Int)

/** Kedalaman layar: menentukan arah transisi (maju = geser dari kanan). */
private fun depth(key: String) = when (key) {
    "settings" -> 1
    "appearance" -> 2
    else -> 0
}

@Composable
fun NexoraApp(settings: SettingsStore) {
    val ctx = LocalContext.current
    val vm: NexoraViewModel = viewModel()
    val t = Nx.tokens
    val off = t.motion == MotionLevel.OFF

    var tab by rememberSaveable { mutableStateOf(Tab.PHOTOS) }
    var route by rememberSaveable { mutableStateOf("") }
    var viewer by remember { mutableStateOf<ViewerState?>(null) }
    var lastViewer by remember { mutableStateOf<ViewerState?>(null) }
    var hasAccess by remember { mutableStateOf(hasMediaAccess(ctx)) }
    val photosGrid = rememberLazyGridState()

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasAccess = hasMediaAccess(ctx)
        if (!hasAccess) Toast.makeText(ctx, "Izin media ditolak", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(hasAccess) { if (hasAccess) vm.refresh() }
    LaunchedEffect(viewer) { if (viewer != null) lastViewer = viewer }

    BackHandler(enabled = route.isEmpty() && tab != Tab.PHOTOS) { tab = Tab.PHOTOS }
    BackHandler(enabled = route == "settings") { route = "" }
    BackHandler(enabled = route == "appearance") { route = "settings" }
    BackHandler(enabled = viewer != null) { viewer = null }

    val bars = WindowInsets.systemBars.asPaddingValues()
    val contentPadding = PaddingValues(
        start = 6.dp, end = 6.dp,
        top = bars.calculateTopPadding() + 76.dp,
        bottom = bars.calculateBottomPadding() + 104.dp,
    )
    val searchPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 8.dp, bottom = bars.calculateBottomPadding() + 104.dp)
    val subPadding = PaddingValues(bottom = bars.calculateBottomPadding() + 24.dp)
    val open: (List<MediaItem>, Int) -> Unit = { list, i -> viewer = ViewerState(list, i) }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()

        val key = if (route.isEmpty()) tab.name else route
        AnimatedContent(
            targetState = key,
            modifier = Modifier.fillMaxSize(),
            label = "screens",
            transitionSpec = {
                if (off) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val from = depth(initialState)
                    val to = depth(targetState)
                    val ease = tween<androidx.compose.ui.unit.IntOffset>(460, easing = FastOutSlowInEasing)
                    when {
                        to > from -> (slideInHorizontally(ease) { it / 3 } + fadeIn(tween(320))) togetherWith
                            (slideOutHorizontally(ease) { -it / 5 } + fadeOut(tween(220)))
                        to < from -> (slideInHorizontally(ease) { -it / 5 } + fadeIn(tween(320))) togetherWith
                            (slideOutHorizontally(ease) { it / 3 } + fadeOut(tween(220)))
                        else -> (fadeIn(tween(380, delayMillis = 60)) + scaleIn(tween(380, delayMillis = 60), initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 1.03f))
                    }
                }
            },
        ) { k ->
            when (k) {
                "settings" -> SettingsScreen(subPadding, onBack = { route = "" }, onRoute = { route = it })
                "appearance" -> AppearanceScreen(settings, subPadding, onBack = { route = "settings" })
                Tab.SAFE.name -> SafeScreen(contentPadding)
                Tab.ALBUMS.name -> AlbumsScreen(vm.media, settings.gridColumns, contentPadding, open)
                Tab.SEARCH.name -> SearchScreen(vm.media, settings.gridColumns, searchPadding, open)
                else -> PhotosScreen(
                    media = vm.media, hasAccess = hasAccess, loading = vm.loading,
                    columns = settings.gridColumns, gridState = photosGrid, padding = contentPadding,
                    onRequestAccess = { permLauncher.launch(mediaPermissions()) },
                    onOpen = open,
                )
            }
        }

        // Bar atas ala Google Foto (disembunyikan di Cari & halaman pengaturan)
        AnimatedVisibility(
            visible = route.isEmpty() && tab != Tab.SEARCH,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            GlassTopBar(
                onSearch = { tab = Tab.SEARCH },
                onProfile = { route = "settings" },
                modifier = Modifier.padding(top = bars.calculateTopPadding() + 8.dp).padding(horizontal = 12.dp),
            )
        }

        // Kapsul navigasi kaca melayang
        AnimatedVisibility(
            visible = route.isEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically(spring(dampingRatio = 0.7f, stiffness = 300f)) { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            FloatingNav(
                current = tab,
                showLabels = settings.navLabels,
                onSelect = { tab = it },
                modifier = Modifier.padding(bottom = bars.calculateBottomPadding() + 12.dp).padding(horizontal = 16.dp),
            )
        }

        // Penampil media layar penuh
        AnimatedVisibility(
            visible = viewer != null,
            enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = 350f), initialScale = 0.9f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.95f),
        ) {
            (viewer ?: lastViewer)?.let { v -> MediaViewer(v.items, v.index, onClose = { viewer = null }) }
        }
    }
}
