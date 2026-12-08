package com.nexoracloud.app.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.cloud.DriveApi
import com.nexoracloud.app.data.cloud.GitHubApi
import com.nexoracloud.app.data.cloud.RemoteFile
import com.nexoracloud.app.data.cloud.RepoEntry
import com.nexoracloud.app.transfer.UploadRequest
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.components.staggerIn
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.humanSize
import com.nexoracloud.app.util.mimeFromName
import kotlinx.coroutines.launch

@Composable
fun SourcesScreen(settings: SettingsStore, padding: PaddingValues, onBack: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("gdrive") }

    var gToken by remember { mutableStateOf(settings.str("gdrive_token")) }
    var gFolder by remember { mutableStateOf(settings.str("gdrive_folder", "Nexora")) }
    var ghToken by remember { mutableStateOf(settings.str("gh_token")) }
    var ghRepo by remember { mutableStateOf(settings.str("gh_repo")) }
    var ghBranch by remember { mutableStateOf(settings.str("gh_branch", "main")) }
    var ghFolder by remember { mutableStateOf(settings.str("gh_folder", "Nexora")) }

    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<RemoteFile>>(emptyList()) }
    var repos by remember { mutableStateOf<List<RepoEntry>>(emptyList()) }
    var newRepo by remember { mutableStateOf("nexora-cloud") }

    fun guard(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() } catch (e: Exception) { status = e.message ?: "Terjadi kesalahan"; Toast.makeText(ctx, status, Toast.LENGTH_LONG).show() } finally { busy = false }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val reqs = uris.map { u: Uri ->
                var n = u.lastPathSegment ?: "file"; var sz = 0L
                runCatching { ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) { c.getString(0)?.let { n = it }; sz = c.getLong(1) } } }
                UploadRequest(u, n, "", 0L, sz, tab, mimeFromName(n))
            }
            Graph.transfers.enqueueUploads(reqs)
            Toast.makeText(ctx, "${reqs.size} berkas masuk antrean ($tab)", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader("Google Drive & GitHub", onBack) }
        item {
            GlassSurface(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.CircleShape, strong = true) {
                Row(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("gdrive" to "Google Drive", "github" to "GitHub").forEach { (id, label) ->
                        val sel = tab == id
                        Box(
                            Modifier.weight(1f).height(42.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                .background(if (sel) t.accent else Color.Transparent).pressable { tab = id; files = emptyList(); status = null },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (sel) Color.White else t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
            }
        }

        if (tab == "gdrive") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Tempel Access Token Google (scope drive.file + drive.readonly), mis. dari OAuth Playground. Token berlaku ±1 jam seperti di versi web.",
                        color = t.palette.muted, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    GlassField(gToken, { gToken = it }, "Access Token", password = true)
                    GlassField(gFolder, { gFolder = it }, "Folder tujuan di Drive")
                    PrimaryButton("Simpan & tes koneksi", {
                        settings.put("gdrive_token", gToken.trim()); settings.put("gdrive_folder", gFolder.trim())
                        guard { status = "Terhubung sebagai ${DriveApi.testToken(gToken)}"; Graph.log.ok("Google Drive terhubung") }
                    }, loading = busy, enabled = gToken.isNotBlank())
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Gunakan Personal Access Token (PAT) dengan izin repo. Berkas dibatasi ±25 MB per berkas oleh GitHub.", color = t.palette.muted, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    GlassField(ghToken, { ghToken = it }, "Personal Access Token", password = true)
                    GlassField(ghRepo, { ghRepo = it }, "Repo (owner/nama)")
                    GlassField(ghBranch, { ghBranch = it }, "Branch")
                    GlassField(ghFolder, { ghFolder = it }, "Folder tujuan di repo")
                    PrimaryButton("Simpan & verifikasi", {
                        settings.put("gh_token", ghToken.trim()); settings.put("gh_repo", ghRepo.trim()); settings.put("gh_branch", ghBranch.trim().ifEmpty { "main" }); settings.put("gh_folder", ghFolder.trim())
                        guard {
                            val u = GitHubApi.verifyUser(ghToken)
                            status = "Akun: $u — " + GitHubApi.verifyRepo(ghRepo, ghToken)
                            Graph.log.ok("GitHub terverifikasi ($u)")
                        }
                    }, loading = busy, enabled = ghToken.isNotBlank() && ghRepo.contains('/'))
                    PrimaryButton("Pilih dari repositori saya", { guard { repos = GitHubApi.listRepos(ghToken) } }, tonal = true, enabled = ghToken.isNotBlank() && !busy)
                    repos.take(30).forEach { r ->
                        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), onClick = { ghRepo = r.fullName; ghBranch = r.defaultBranch; repos = emptyList() }) {
                            Text("${r.fullName}${if (r.isPrivate) "  🔒" else ""}", color = t.palette.text, modifier = Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { GlassField(newRepo, { newRepo = it }, "Nama repo baru") }
                        Box(Modifier.weight(0.6f)) {
                            PrimaryButton("Buat", { guard { val r = GitHubApi.createRepo(ghToken, newRepo, true); ghRepo = r.fullName; ghBranch = r.defaultBranch; status = "Repo ${r.fullName} dibuat" } }, tonal = true, enabled = ghToken.isNotBlank() && !busy)
                        }
                    }
                }
            }
        }

        status?.let { item { Text(it, color = t.palette.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp)) } }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Unggah berkas", { picker.launch(arrayOf("*/*")) }, Modifier.weight(1f))
                PrimaryButton("Muat daftar", {
                    guard {
                        files = if (tab == "gdrive") DriveApi.listFiles(settings.str("gdrive_token"))
                        else GitHubApi.listFiles(settings.str("gh_repo"), settings.str("gh_branch", "main"), settings.str("gh_token"))
                        status = "${files.size} berkas ditemukan"
                    }
                }, Modifier.weight(1f), tonal = true, loading = busy)
            }
        }

        itemsIndexed(files, key = { _, f -> f.source + f.id }) { i, f ->
            GlassSurface(Modifier.fillMaxWidth().staggerIn(i), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, color = t.palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(humanSize(f.sizeBytes), f.folder.ifEmpty { "/" }).joinToString(" • "), color = t.palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).pressable {
                        Graph.transfers.enqueueRemoteDownload(f); Toast.makeText(ctx, "Mengunduh ${f.name}", Toast.LENGTH_SHORT).show()
                    }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Download, "Unduh", tint = t.accent) }
                    Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).pressable {
                        guard {
                            if (f.source == "gdrive") DriveApi.delete(settings.str("gdrive_token"), f.id)
                            else GitHubApi.delete(settings.str("gh_repo"), settings.str("gh_branch", "main"), settings.str("gh_token"), f.id, f.extra)
                            files = files.filterNot { it.id == f.id }
                            Graph.log.info("Hapus ${f.name} dari ${f.source}")
                        }
                    }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Delete, "Hapus", tint = t.palette.muted) }
                }
            }
        }
        item { if (busy) Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = t.accent) } }
    }
}
