package com.oled.files
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

val Bg = Color.Black; val Blue = Color(0xFF5AA9FF); val BlueDeep = Color(0xFF2F6BB0)
val Panel = Color(0xFF070B12); val Line = Color(0xFF16243A)

@Composable fun OledTheme(c: @Composable () -> Unit) = MaterialTheme(
    darkColorScheme(background = Bg, surface = Bg, surfaceContainer = Panel, surfaceVariant = Panel, primary = Blue,
        secondaryContainer = Color(0xFF0E1D33), onSecondaryContainer = Blue, outline = Line, onSurface = Color(0xFFE6EEF9),
        onSurfaceVariant = Color(0xFF8FA3BD)), content = c)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        setContent { OledTheme { App(Repo(this)) { open(it) } } }
    }
    fun open(f: File) {
        val u = FileProvider.getUriForFile(this, "$packageName.fp", f)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(u, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable fun App(repo: Repo, open: (File) -> Unit) {
    val ctx = LocalContext.current
    var ok by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ok = Environment.isExternalStorageManager() }
    if (!ok) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Accès à tous les fichiers requis"); Spacer(Modifier.height(16.dp))
            Button({ ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }) { Text("Autoriser") }
        }; return
    }
    val root = Environment.getExternalStorageDirectory()
    var tab by remember { mutableIntStateOf(0) }
    var dir by remember { mutableStateOf(root) }
    var tick by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(setOf<File>()) }
    var clip by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) }
    var query by remember { mutableStateOf("") }
    var dlg by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    val files by produceState(emptyList<File>(), dir, tick, query) {
        value = withContext(Dispatchers.IO) { if (query.length > 1) repo.search(dir, query) else repo.list(dir) }
    }
    val trashed = remember(tab, tick) { repo.items() }
    fun refresh() { tick++; sel = emptySet() }
    BackHandler(sel.isNotEmpty() || (tab == 0 && dir != root)) { if (sel.isNotEmpty()) sel = emptySet() else dir = dir.parentFile ?: root }

    Scaffold(containerColor = Bg,
        topBar = {
            if (sel.isNotEmpty()) TopAppBar(title = { Text("${sel.size}") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Panel),
                navigationIcon = { IconButton({ sel = emptySet() }) { Icon(Icons.Default.Close, null) } },
                actions = {
                    IconButton({ clip = sel.toList() to false; sel = emptySet() }) { Icon(Icons.Default.ContentCopy, null) }
                    IconButton({ clip = sel.toList() to true; sel = emptySet() }) { Icon(Icons.Default.ContentCut, null) }
                    if (sel.size == 1) IconButton({ text = sel.first().name; dlg = "rename" }) { Icon(Icons.Default.DriveFileRenameOutline, null) }
                    IconButton({ sel.forEach(repo::toTrash); refresh() }) { Icon(Icons.Default.Delete, null) }
                })
            else TopAppBar(title = { Text(when (tab) { 0 -> if (dir == root) "Stockage interne" else dir.name; 1 -> "Corbeille"; 2 -> "Distant"; else -> "Cloud" }) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                actions = {
                    if (tab == 0) IconButton({ text = ""; dlg = "mkdir" }) { Icon(Icons.Default.CreateNewFolder, null) }
                    if (tab == 1) IconButton({ repo.emptyTrash(); refresh() }) { Icon(Icons.Default.DeleteForever, null) }
                })
        },
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                listOf(Icons.Default.Folder to "Fichiers", Icons.Default.Delete to "Corbeille", Icons.Default.Dns to "Distant", Icons.Default.Cloud to "Cloud")
                    .forEachIndexed { i, (ic, l) -> NavigationBarItem(tab == i, { tab = i }, { Icon(ic, null) }, label = { Text(l) }) }
            }
        },
        floatingActionButton = {
            val c = clip
            if (tab == 0 && c != null) FloatingActionButton({
                c.first.forEach { if (c.second) repo.move(it, dir) else repo.copy(it, dir) }; clip = null; refresh()
            }, containerColor = BlueDeep) { Icon(Icons.Default.ContentPaste, null) }
        }) { pad ->
        Column(Modifier.padding(pad)) {
            when (tab) {
                0 -> {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), singleLine = true,
                        placeholder = { Text("Rechercher") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                    LazyColumn { items(files, key = { it.absolutePath }) { f ->
                        val on = f in sel
                        ListItem({ Text(f.name, maxLines = 1) }, Modifier.combinedClickable(
                            onClick = { if (sel.isNotEmpty()) sel = if (on) sel - f else sel + f else if (f.isDirectory) { query = ""; dir = f } else open(f) },
                            onLongClick = { sel = sel + f }),
                            supportingContent = { Text(repo.size(f)) },
                            leadingContent = { Icon(if (f.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile, null, tint = if (f.isDirectory) Blue else BlueDeep) },
                            colors = ListItemDefaults.colors(containerColor = if (on) Color(0xFF0E1D33) else Bg))
                    } }
                }
                1 -> LazyColumn { items(trashed, key = { it.first.name }) { (box, f, origin) ->
                    ListItem({ Text(f.name, maxLines = 1) }, supportingContent = { Text(origin, maxLines = 1) },
                        leadingContent = { Icon(Icons.Default.Delete, null, tint = BlueDeep) },
                        trailingContent = { Row {
                            IconButton({ repo.restore(box, f, origin); refresh() }) { Icon(Icons.Default.RestoreFromTrash, null, tint = Blue) }
                            IconButton({ repo.purge(box); refresh() }) { Icon(Icons.Default.DeleteForever, null) }
                        } }, colors = ListItemDefaults.colors(containerColor = Bg))
                } }
                else -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                    Text(if (tab == 2) "SFTP · FTP · WebDAV · SMB\n(à brancher : voir README)" else "Google Drive · OneDrive · Dropbox\n(à brancher : voir README)")
                }
            }
        }
    }
    dlg?.let { kind ->
        AlertDialog(onDismissRequest = { dlg = null },
            title = { Text(if (kind == "mkdir") "Nouveau dossier" else "Renommer") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton({
                if (kind == "mkdir") repo.mkdir(dir, text) else repo.rename(sel.first(), text)
                dlg = null; refresh() }) { Text("OK") } },
            dismissButton = { TextButton({ dlg = null }) { Text("Annuler") } })
    }
}
