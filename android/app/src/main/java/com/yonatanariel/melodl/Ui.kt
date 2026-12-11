package com.yonatanariel.melodl

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.yonatanariel.melodl.core.AudioFormat
import com.yonatanariel.melodl.core.SearchResult

private val Red = Color(0xFFE53935)

@Composable
fun MelodlScreen(vm: MainViewModel) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Red, secondary = Red, tertiary = Red)) {
        Surface(Modifier.fillMaxSize()) { Content(vm) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Content(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var formatDialog by remember { mutableStateOf(false) }

    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Melodl", fontWeight = FontWeight.Bold) },
                actions = {
                    TextButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("menu")) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Format: ${ui.format.label}") },
                            onClick = { menuOpen = false; formatDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Update yt-dlp") },
                            onClick = { menuOpen = false; vm.updateYtDlp() },
                            modifier = Modifier.testTag("update"),
                        )
                        DropdownMenuItem(
                            text = { Text("Clear finished downloads") },
                            onClick = { menuOpen = false; vm.clearFinished() },
                        )
                        val v = (engine as? EngineStatus.Ready)?.version
                        DropdownMenuItem(text = { Text("yt-dlp ${v ?: "…"} · app ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall) }, onClick = { menuOpen = false })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            EngineBanner(engine)
            QueryBar(ui.query, vm::onQueryChange, vm::submit)
            val active = downloads.count { it.isActive }
            TabRow(selectedTabIndex = ui.tab) {
                Tab(selected = ui.tab == 0, onClick = { vm.selectTab(0) }, text = { Text("Search") }, modifier = Modifier.testTag("tab_search"))
                Tab(
                    selected = ui.tab == 1, onClick = { vm.selectTab(1) },
                    text = { Text(if (active > 0) "Downloads ($active)" else "Downloads") },
                    modifier = Modifier.testTag("tab_downloads"),
                )
            }
            when (ui.tab) {
                0 -> SearchPane(ui.search, ui.format) { r -> vm.download(r.url, r.title) }
                else -> DownloadsPane(downloads, vm)
            }
        }
    }

    if (formatDialog) {
        AlertDialog(
            onDismissRequest = { formatDialog = false },
            confirmButton = { TextButton(onClick = { formatDialog = false }) { Text("Done") } },
            title = { Text("Audio format") },
            text = {
                Column {
                    AudioFormat.entries.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = ui.format == f, onClick = { vm.setFormat(f) })
                            Text(f.label)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "YouTube's best audio is Opus at about 130–160 kbps. MP3 320 is the most compatible; " +
                            "\"Original\" keeps YouTube's file untouched (smaller, same sound).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
        )
    }
}

@Composable
private fun EngineBanner(status: EngineStatus) {
    val text = when (status) {
        EngineStatus.Preparing -> "Preparing the downloader (first launch takes a few seconds)…"
        EngineStatus.Updating -> "Updating yt-dlp…"
        is EngineStatus.Failed -> status.message
        is EngineStatus.Ready -> null
    } ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("engine_banner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (status !is EngineStatus.Failed) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun QueryBar(query: String, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val focus = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query,
            onValueChange = onChange,
            modifier = Modifier.weight(1f).testTag("query"),
            placeholder = { Text("Search YouTube or paste a link") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSubmit() }),
            trailingIcon = {
                if (query.isEmpty()) {
                    TextButton(onClick = { clipboard.getText()?.text?.let(onChange) }) { Text("Paste") }
                } else {
                    TextButton(onClick = { onChange("") }) { Text("✕") }
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        Button(onClick = { focus.clearFocus(); onSubmit() }, modifier = Modifier.testTag("go")) { Text("Go") }
    }
}

@Composable
private fun SearchPane(state: SearchState, format: AudioFormat, onDownload: (SearchResult) -> Unit) {
    when (state) {
        SearchState.Idle -> Hint("Type a song name, or paste a YouTube link and tap Go.\n\nTip: in the YouTube app tap Share → Melodl to download straight away.")
        SearchState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.testTag("searching"))
        }
        is SearchState.Error -> Hint(state.message)
        is SearchState.Results -> if (state.items.isEmpty()) Hint("No videos found for \"${state.query}\".") else {
            val button = if (format == AudioFormat.MP3_320) "MP3" else "Save"
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("results")) {
                items(state.items, key = { it.id }) { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().testTag("result")) {
                        AsyncImage(
                            model = r.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                listOfNotNull(r.channel, if (r.isLive) "LIVE" else r.durationText).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalButton(onClick = { onDownload(r) }, enabled = !r.isLive, modifier = Modifier.testTag("download_${r.id}")) { Text(button) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsPane(items: List<DownloadItem>, vm: MainViewModel) {
    if (items.isEmpty()) { Hint("Nothing downloaded yet. Files are saved to Music/${MediaSaver.FOLDER}."); return }
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items, key = { it.id }) { d ->
            Card(Modifier.fillMaxWidth().testTag("download_item")) {
                Column(Modifier.padding(12.dp)) {
                    Text(d.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    val status = when (d.state) {
                        DownloadState.QUEUED -> "Waiting…"
                        DownloadState.DOWNLOADING -> "Downloading ${d.progress.toInt()}%"
                        DownloadState.CONVERTING -> if (d.format == AudioFormat.MP3_320) "Converting to MP3 320 kbps…" else "Finishing…"
                        DownloadState.SAVING -> "Saving…"
                        DownloadState.DONE -> "Saved to ${d.savedLocation}/${d.savedName}"
                        DownloadState.FAILED -> d.error ?: "Failed"
                        DownloadState.CANCELED -> "Canceled"
                    }
                    Text(
                        status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("dl_status"),
                        color = if (d.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (d.state) {
                        DownloadState.DOWNLOADING -> LinearProgressIndicator(progress = { d.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                        DownloadState.QUEUED, DownloadState.CONVERTING, DownloadState.SAVING ->
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                        else -> Unit
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (d.isActive) TextButton(onClick = { vm.cancel(d.id) }) { Text("Cancel") }
                        if (d.state == DownloadState.DONE && d.savedUri != null) {
                            TextButton(onClick = { open(context, d) }, modifier = Modifier.testTag("play")) { Text("Play") }
                            TextButton(onClick = { share(context, d) }) { Text("Share") }
                        }
                        if (d.state == DownloadState.FAILED || d.state == DownloadState.CANCELED) {
                            TextButton(onClick = { vm.retry(d.id) }) { Text("Retry") }
                            TextButton(onClick = { vm.remove(d.id) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("hint"))
    }
}

private fun open(context: Context, d: DownloadItem) {
    val mime = if (d.savedName?.endsWith(".mp3", true) == true) "audio/mpeg" else "audio/*"
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(d.savedUri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { context.startActivity(intent) } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No music player app found", Toast.LENGTH_SHORT).show()
    }
}

private fun share(context: Context, d: DownloadItem) {
    val intent = Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM, d.savedUri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Share ${d.savedName}"))
}
