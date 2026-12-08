package com.nexoracloud.app

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import com.nexoracloud.app.transfer.UploadRequest
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.data.backup.AutoBackup
import com.nexoracloud.app.ui.screens.ActivityScreen
import com.nexoracloud.app.ui.screens.BackupScreen
import com.nexoracloud.app.ui.screens.DuplicatesScreen
import com.nexoracloud.app.ui.screens.GeneralScreen
import com.nexoracloud.app.ui.screens.SourcesScreen
import com.nexoracloud.app.ui.screens.StorageScreen
import com.nexoracloud.app.ui.screens.TrashScreen
import com.nexoracloud.app.ui.components.EmptyState
import com.nexoracloud.app.ui.components.MeshBackground as LockBackdrop
import com.nexoracloud.app.util.authenticate
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest
import kotlinx.coroutines.launch
import com.nexoracloud.app.ui.screens.ChannelsScreen
import com.nexoracloud.app.ui.screens.CloudScreen
import com.nexoracloud.app.ui.screens.TelegramLoginScreen
import com.nexoracloud.app.ui.screens.TransfersScreen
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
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
private val subRoutes = setOf(
    "appearance", "cloud", "transfers", "sources", "duplicates", "trash", "activity", "storage",
    "backup", "general", "behavior", "privacy", "memory", "about",
)

private fun depth(key: String) = when {
    key == "settings" -> 1
    key in subRoutes -> 2
    key == "login" || key == "channels" -> 3
    else -> 0
}

private fun parentOf(route: String) = when {
    route in subRoutes -> "settings"
    route == "login" || route == "channels" -> "cloud"
    else -> ""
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
    var selection by remember { mutableStateOf(setOf<Long>()) }
    val scope = rememberCoroutineScope()
    var locked by rememberSaveable { mutableStateOf(settings.bool("app_lock")) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP && settings.bool("app_lock")) locked = true }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val deleteOriginals = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.refresh() }
    val auth by Graph.td.auth.collectAsState()

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        AutoBackup.apply(ctx, settings)
        // Lanjutkan sesi Telegram yang tersimpan secara otomatis
        if (settings.hasTelegramCreds) {
            runCatching { Graph.td.start(settings.apiId.toInt(), settings.apiHash, proxy = settings.proxyConfig()) }
        }
    }

    fun unlockWithBiometric() {
        (ctx as? FragmentActivity)?.let { act ->
            authenticate(act, "Buka Nexora Cloud") { ok, err ->
                if (ok) locked = false
                else if (err != null && err.contains("belum diatur")) { settings.put("app_lock", false); locked = false }
            }
        }
    }
    LaunchedEffect(locked) { if (locked) unlockWithBiometric() }

    val toVault: (List<MediaItem>) -> Unit = { items ->
        scope.launch {
            var ok = 0
            items.forEach { m -> try { Graph.vault.add(m.uri); ok++ } catch (e: Exception) { Toast.makeText(ctx, "${m.name}: ${e.message}", Toast.LENGTH_SHORT).show() } }
            Graph.log.ok("$ok berkas dipindah ke brankas Aman")
            Toast.makeText(ctx, "$ok berkas dienkripsi ke Aman", Toast.LENGTH_SHORT).show()
            selection = emptySet()
            if (ok > 0 && settings.bool("vault_delete_original") && Build.VERSION.SDK_INT >= 30) {
                runCatching {
                    val sender = MediaStore.createDeleteRequest(ctx.contentResolver, items.map { it.uri }).intentSender
                    deleteOriginals.launch(IntentSenderRequest.Builder(sender).build())
                }
            }
        }
    }

    val upload: (List<MediaItem>) -> Unit = { items ->
        if (!auth.ready) {
            Toast.makeText(ctx, "Masuk Telegram dulu untuk mengunggah", Toast.LENGTH_SHORT).show()
            route = "login"
        } else if (items.isNotEmpty()) {
            Graph.transfers.enqueueUploads(
                items.map {
                    UploadRequest(it.uri, it.name, "Cadangan/${it.bucket}", settings.cloudChatId, it.size)
                },
            )
            Toast.makeText(ctx, "${items.size} berkas masuk antrean unggah", Toast.LENGTH_SHORT).show()
            selection = emptySet()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasAccess = hasMediaAccess(ctx)
        if (!hasAccess) Toast.makeText(ctx, "Izin media ditolak", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(hasAccess) { if (hasAccess) vm.refresh() }
    LaunchedEffect(viewer) { if (viewer != null) lastViewer = viewer }

    BackHandler(enabled = route.isEmpty() && tab != Tab.PHOTOS) { tab = Tab.PHOTOS }
    BackHandler(enabled = route.isNotEmpty()) { route = parentOf(route) }
    BackHandler(enabled = selection.isNotEmpty() && route.isEmpty()) { selection = emptySet() }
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
                "cloud" -> CloudScreen(settings, subPadding, onBack = { route = "settings" }, onRoute = { route = it })
                "login" -> TelegramLoginScreen(settings, subPadding, onBack = { route = "cloud" }, onDone = { route = "cloud" })
                "channels" -> ChannelsScreen(settings, subPadding, onBack = { route = "cloud" })
                "transfers" -> TransfersScreen(subPadding, onBack = { route = "settings" })
                "sources" -> SourcesScreen(settings, subPadding, onBack = { route = "settings" })
                "duplicates" -> DuplicatesScreen(settings, subPadding, onBack = { route = "settings" })
                "trash" -> TrashScreen(subPadding, onBack = { route = "settings" })
                "activity" -> ActivityScreen(subPadding, onBack = { route = "settings" })
                "storage" -> StorageScreen(settings, subPadding, onBack = { route = "settings" })
                "backup" -> BackupScreen(settings, subPadding, onBack = { route = "settings" })
                "general", "behavior", "privacy", "memory", "about" -> GeneralScreen(k, settings, subPadding, onBack = { route = "settings" })
                Tab.SAFE.name -> SafeScreen(settings, contentPadding)
                Tab.ALBUMS.name -> AlbumsScreen(vm.media, settings.gridColumns, contentPadding, open)
                Tab.SEARCH.name -> SearchScreen(vm.media, settings.gridColumns, searchPadding, open)
                else -> PhotosScreen(
                    media = vm.media, hasAccess = hasAccess, loading = vm.loading,
                    columns = settings.gridColumns, gridState = photosGrid, padding = contentPadding,
                    onRequestAccess = { permLauncher.launch(mediaPermissions()) },
                    onOpen = open,
                    selected = selection,
                    onLongPress = { m -> selection = selection + m.id },
                    onToggle = { m -> selection = if (m.id in selection) selection - m.id else selection + m.id },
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
            if (selection.isNotEmpty() && tab == Tab.PHOTOS) {
                GlassSurface(
                    Modifier.padding(top = bars.calculateTopPadding() + 8.dp).padding(horizontal = 12.dp)
                        .fillMaxWidth().height(56.dp),
                    shape = CircleShape, strong = true,
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(44.dp).pressable { selection = emptySet() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, "Batal", tint = t.palette.text) }
                        Text(
                            "${selection.size} dipilih", color = t.palette.text, fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 6.dp),
                        )
                        Row(
                            Modifier.height(42.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.18f))
                                .pressable { toVault(vm.media.filter { it.id in selection }) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = t.accent)
                            Text("Aman", color = t.accent, fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.size(8.dp))
                        Row(
                            Modifier.height(42.dp).clip(CircleShape).background(t.accent)
                                .pressable { upload(vm.media.filter { it.id in selection }) }
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Upload, null, tint = androidx.compose.ui.graphics.Color.White)
                            Text("Unggah", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                GlassTopBar(
                    onSearch = { tab = Tab.SEARCH },
                    onProfile = { route = "settings" },
                    modifier = Modifier.padding(top = bars.calculateTopPadding() + 8.dp).padding(horizontal = 12.dp),
                )
            }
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
            (viewer ?: lastViewer)?.let { v -> MediaViewer(v.items, v.index, onClose = { viewer = null }, onUpload = { m -> upload(listOf(m)) }) }
        }

        // Kunci aplikasi
        AnimatedVisibility(visible = locked, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                LockBackdrop()
                EmptyState(Icons.Rounded.Lock, "Nexora Cloud terkunci", "Verifikasi dengan sidik jari, wajah, atau kunci layar untuk melanjutkan.", "Buka kunci", onAction = { unlockWithBiometric() })
            }
        }
    }
}
