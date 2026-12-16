package com.yonatanariel.melodl

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.yonatanariel.melodl.core.AudioFormat
import com.yonatanariel.melodl.core.SearchResult
import com.yonatanariel.melodl.core.YouTubeLinks

@Composable
fun MelodlScreen(vm: MainViewModel) {
    MelodlTheme {
        Surface(Modifier.fillMaxSize(), color = Palette.Ink) {
            Box(Modifier.fillMaxSize().drawBehind { drawTopGlow() }) { Content(vm) }
        }
    }
}

@Composable
private fun Content(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var formatSheet by remember { mutableStateOf(false) }

    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    // The newest download of each video, so a search result can show its own progress.
    val byVideo: Map<String, DownloadItem> = remember(downloads) {
        val map = HashMap<String, DownloadItem>()
        downloads.asReversed().forEach { d -> YouTubeLinks.extractVideoId(d.url)?.let { map[it] = d } }
        map
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, shape = RoundedCornerShape(14.dp), containerColor = Palette.PlumRaised, contentColor = Palette.Text)
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Header(
                format = ui.format,
                version = (engine as? EngineStatus.Ready)?.version,
                onFormat = { formatSheet = true },
                onUpdate = vm::updateYtDlp,
                onClearFinished = vm::clearFinished,
            )
            EngineBanner(engine)
            QueryArea(
                query = ui.query,
                onChange = vm::onQueryChange,
                onSubmit = vm::submit,
                onPaste = {
                    val clip = readClipboard(context)
                    if (clip.isNullOrBlank()) Toast.makeText(context, "Your clipboard is empty", Toast.LENGTH_SHORT).show()
                    else vm.onQueryChange(clip.trim())
                },
                onPasteAndDownload = { vm.pasteAndDownload(readClipboard(context)) },
            )
            Tabs(
                selected = ui.tab,
                active = downloads.count { it.isActive },
                onSelect = vm::selectTab,
            )
            when (ui.tab) {
                0 -> SearchPane(
                    state = ui.search,
                    byVideo = byVideo,
                    onDownload = { r -> vm.download(r.url, r.title) },
                    onRetry = { d -> vm.retry(d.id) },
                    onOpen = { d -> open(context, d) },
                )
                else -> DownloadsPane(downloads, vm)
            }
        }
    }

    if (formatSheet) FormatSheet(ui.format, vm::setFormat) { formatSheet = false }
}

/* ---------- Header ---------- */

@Composable
private fun Header(
    format: AudioFormat,
    version: String?,
    onFormat: () -> Unit,
    onUpdate: () -> Unit,
    onClearFinished: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoMark(Modifier.width(30.dp))
        Spacer(Modifier.width(10.dp))
        Text("Melodl", style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
        Spacer(Modifier.weight(1f))
        // The current format, one tap from changing it.
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .border(1.dp, Palette.Line, RoundedCornerShape(50))
                .clickable(onClick = onFormat)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("format"),
        ) {
            Text(
                if (format == AudioFormat.MP3_320) "MP3 320" else "Original",
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Lilac,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("menu")) {
                Icon(Icons.More, contentDescription = "More options", tint = Palette.Muted)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = Palette.PlumRaised,
                shape = RoundedCornerShape(14.dp),
            ) {
                DropdownMenuItem(
                    text = { Text("Update yt-dlp") },
                    onClick = { menuOpen = false; onUpdate() },
                    modifier = Modifier.testTag("update"),
                )
                DropdownMenuItem(
                    text = { Text("Clear finished downloads") },
                    onClick = { menuOpen = false; onClearFinished() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            "yt-dlp ${version ?: "loading"}, app ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    },
                    onClick = { menuOpen = false },
                    enabled = false,
                )
            }
        }
    }
}

/** The app's mark: sound bars with a download arrow under the middle one. Same shape as the launcher icon. */
@Composable
fun LogoMark(modifier: Modifier = Modifier, brush: Brush? = null) {
    // Drawn in the launcher icon's own coordinates: a 56 x 50 box whose corner is (26, 29).
    Canvas(modifier.aspectRatio(56f / 50f).semantics { contentDescription = "Melodl" }) {
        val s = size.width / 56f
        val paint = brush ?: Brush.linearGradient(
            listOf(Color(0xFFFFC56E), Palette.Coral),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        fun p(x: Float, y: Float) = Offset((x - 26f) * s, (y - 29f) * s)
        val bars = listOf(
            Triple(26f, 47f, 59f), Triple(38f, 39f, 61f), Triple(50.5f, 29f, 67f),
            Triple(63f, 39f, 61f), Triple(75f, 47f, 59f),
        )
        bars.forEach { (x, top, bottom) ->
            drawRoundRect(
                brush = paint,
                topLeft = p(x, top),
                size = Size(7f * s, (bottom - top) * s),
                cornerRadius = CornerRadius(3.5f * s),
            )
        }
        val head = Path().apply {
            val a = p(45f, 63f); moveTo(a.x, a.y)
            val b = p(63f, 63f); lineTo(b.x, b.y)
            val c1 = p(65f, 63f); val e1 = p(63.87f, 64.65f); quadraticTo(c1.x, c1.y, e1.x, e1.y)
            val d = p(55.13f, 77.35f); lineTo(d.x, d.y)
            val c2 = p(54f, 79f); val e2 = p(52.87f, 77.35f); quadraticTo(c2.x, c2.y, e2.x, e2.y)
            val f = p(44.13f, 64.65f); lineTo(f.x, f.y)
            val c3 = p(43f, 63f); val e3 = p(45f, 63f); quadraticTo(c3.x, c3.y, e3.x, e3.y)
            close()
        }
        drawPath(head, paint)
    }
}

/* ---------- Engine status ---------- */

@Composable
private fun EngineBanner(status: EngineStatus) {
    val text = when (status) {
        EngineStatus.Preparing -> "Getting the downloader ready. The first launch takes a few seconds."
        EngineStatus.Updating -> "Updating yt-dlp so downloads keep working."
        is EngineStatus.Failed -> status.message
        is EngineStatus.Ready -> null
    } ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Plum)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("engine_banner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (status !is EngineStatus.Failed) {
            CircularProgressIndicator(Modifier.size(16.dp), color = Palette.Lilac, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (status is EngineStatus.Failed) Palette.Error else Palette.Muted,
        )
    }
}

/* ---------- Search box and the two paste buttons ---------- */

@Composable
private fun QueryArea(
    query: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPaste: () -> Unit,
    onPasteAndDownload: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = { focus.clearFocus(); keyboard?.hide(); onSubmit() }
    val clearButton: (@Composable () -> Unit)? = if (query.isEmpty()) null else {
        { IconButton(onClick = { onChange("") }) { Icon(Icons.Close, contentDescription = "Clear", tint = Palette.Muted) } }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Plum).border(1.dp, Palette.Line, RoundedCornerShape(18.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = query,
                onValueChange = onChange,
                modifier = Modifier.weight(1f).height(56.dp).testTag("query"),
                placeholder = { Text("Song, artist or YouTube link", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Search, contentDescription = null, tint = Palette.Muted) },
                trailingIcon = clearButton,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                shape = RoundedCornerShape(18.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = Palette.Amber,
                    focusedTextColor = Palette.Text,
                    unfocusedTextColor = Palette.Text,
                    focusedPlaceholderColor = Palette.Muted,
                    unfocusedPlaceholderColor = Palette.Muted,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
            )
            // Search, or download straight away when the box holds a link.
            Box(
                Modifier
                    .padding(end = 8.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (query.isBlank()) SolidColor(Palette.PlumRaised) else Palette.Sunset)
                    .clickable { submit() }
                    .semantics { contentDescription = "Search" }
                    .testTag("go"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Forward, contentDescription = null, tint = if (query.isBlank()) Palette.Muted else Palette.OnAmber, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onPaste,
                modifier = Modifier.weight(1f).height(48.dp).testTag("paste"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Palette.Line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Text),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Paste, contentDescription = null, modifier = Modifier.size(18.dp), tint = Palette.Muted)
                Spacer(Modifier.width(8.dp))
                Text("Paste", maxLines = 1)
            }
            Button(
                onClick = { focus.clearFocus(); onPasteAndDownload() },
                modifier = Modifier.weight(1.6f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(Palette.Sunset).testTag("paste_download"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Palette.OnAmber),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Paste & download", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/* ---------- Tabs ---------- */

@Composable
private fun Tabs(selected: Int, active: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Plum)
            .padding(4.dp),
    ) {
        Segment("Search", selected == 0, null, Modifier.weight(1f).testTag("tab_search")) { onSelect(0) }
        Segment("Downloads", selected == 1, active.takeIf { it > 0 }, Modifier.weight(1f).testTag("tab_downloads")) { onSelect(1) }
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, badge: Int?, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Palette.PlumRaised else Color.Transparent, label = "segment")
    val edge by animateColorAsState(if (selected) Palette.Line else Color.Transparent, label = "segment_edge")
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, edge, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Palette.Text else Palette.Muted)
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Palette.Amber).padding(horizontal = 7.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("$badge", style = MaterialTheme.typography.labelSmall, color = Palette.OnAmber)
            }
        }
    }
}

/* ---------- Search results ---------- */

@Composable
private fun SearchPane(
    state: SearchState,
    byVideo: Map<String, DownloadItem>,
    onDownload: (SearchResult) -> Unit,
    onRetry: (DownloadItem) -> Unit,
    onOpen: (DownloadItem) -> Unit,
) {
    when (state) {
        SearchState.Idle -> EmptyState(
            title = "Find a song",
            body = "Three ways to get one:",
            ways = listOf(
                Icons.Search to "Search by song or artist",
                Icons.Download to "Copy a YouTube link, then tap Paste & download",
                Icons.Share to "In the YouTube app, tap Share and pick Melodl",
            ),
            lit = true,
        )
        SearchState.Loading -> Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(Modifier.size(32.dp).testTag("searching"), color = Palette.Amber, strokeWidth = 3.dp)
            Spacer(Modifier.height(14.dp))
            Text("Searching YouTube", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        is SearchState.Error -> EmptyState(title = "Search didn't work", body = state.message)
        is SearchState.Results -> if (state.items.isEmpty()) {
            EmptyState(title = "No results", body = "Nothing on YouTube matches “${state.query}”. Try other words.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 24.dp),
                modifier = Modifier.testTag("results"),
            ) {
                itemsIndexed(state.items, key = { _, it -> it.id }) { i, r ->
                    if (i > 0) Box(Modifier.padding(start = 136.dp, end = 6.dp).fillMaxWidth().height(1.dp).background(Palette.Line.copy(alpha = 0.5f)))
                    ResultRow(r, byVideo[r.id], onDownload, onRetry, onOpen)
                }
            }
        }
    }
}

@Composable
private fun ResultRow(
    r: SearchResult,
    item: DownloadItem?,
    onDownload: (SearchResult) -> Unit,
    onRetry: (DownloadItem) -> Unit,
    onOpen: (DownloadItem) -> Unit,
) {
    val act: () -> Unit = {
        when {
            item == null -> onDownload(r)
            item.state == DownloadState.DONE -> onOpen(item)
            item.state == DownloadState.FAILED || item.state == DownloadState.CANCELED -> onRetry(item)
            else -> Unit
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !r.isLive, onClick = act)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag("result"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 118.dp, height = 66.dp).clip(RoundedCornerShape(12.dp)).background(Palette.Plum)) {
            AsyncImage(
                model = r.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val badge = if (r.isLive) "Live" else r.durationText
            if (!badge.isNullOrEmpty()) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                r.title,
                style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                color = Palette.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val channel = r.channel
            if (item != null) {
                val p = overallProgress(item)
                Spacer(Modifier.height(3.dp))
                Text(
                    shortStatus(item, (p * 100).roundToInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = when (item.state) {
                        DownloadState.FAILED, DownloadState.CANCELED -> Palette.Error
                        DownloadState.DONE -> Palette.Saved
                        else -> Palette.Amber
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("row_status"),
                )
            } else if (!channel.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    channel,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = Palette.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        DownloadButton(item, enabled = !r.isLive, onClick = act, modifier = Modifier.testTag("download_${r.id}"))
    }
}

/**
 * How far along a song is, from 0 to 1, across every stage, so the ring and bar never sit still and never go back.
 * Finding the audio takes up to 12%, the download 12% to 82% (94% when no conversion is needed),
 * converting creeps toward 97%, saving 99%, done 100%. Stages with no real number ease slowly toward their cap.
 */
private const val PREP_END = 0.12f

@Composable
private fun overallProgress(d: DownloadItem): Float {
    val downloadEnd = if (d.format == AudioFormat.MP3_320) 0.82f else 0.94f
    val creep = LinearOutSlowInEasing
    val (target, millis, easing) = when (d.state) {
        DownloadState.QUEUED -> Triple(0f, 200, FastOutSlowInEasing)
        DownloadState.PREPARING -> Triple(PREP_END, 12_000, creep)
        DownloadState.DOWNLOADING ->
            Triple(PREP_END + (d.progress / 100f).coerceIn(0f, 1f) * (downloadEnd - PREP_END), 500, FastOutSlowInEasing)
        DownloadState.CONVERTING -> when {
            d.format != AudioFormat.MP3_320 -> Triple(0.97f, 1_500, creep)
            // Real encode progress from the growing MP3 file.
            d.progress > 0f -> Triple(downloadEnd + (d.progress / 100f).coerceIn(0f, 1f) * (0.97f - downloadEnd), 700, FastOutSlowInEasing)
            // Until the first reading arrives, move a little so it doesn't look frozen.
            else -> Triple(downloadEnd + 0.02f, 3_000, creep)
        }
        DownloadState.SAVING -> Triple(0.99f, 500, FastOutSlowInEasing)
        DownloadState.DONE -> Triple(1f, 300, FastOutSlowInEasing)
        DownloadState.FAILED, DownloadState.CANCELED -> Triple(0f, 0, FastOutSlowInEasing)
    }
    // Start from 0 rather than the first target, so a song that is already "finding the audio" when it appears still visibly creeps.
    val anim = remember(d.id) { Animatable(0f) }
    LaunchedEffect(d.id, target, millis) {
        if (millis == 0) anim.snapTo(target) else anim.animateTo(target, tween(millis, easing = easing))
    }
    return anim.value.coerceIn(0f, 1f)
}

/** One-line words for where a song is, used under a search result while it downloads. */
private fun shortStatus(d: DownloadItem, percent: Int): String = when (d.state) {
    DownloadState.QUEUED -> "Waiting in line"
    DownloadState.PREPARING -> "Finding the audio · $percent%"
    DownloadState.DOWNLOADING -> "Downloading · $percent%"
    DownloadState.CONVERTING -> "Converting · $percent%" + (timeLeftText(d.secondsLeft)?.let { " · $it" } ?: "")
    DownloadState.SAVING -> "Saving · $percent%"
    DownloadState.DONE -> "Saved to your music"
    DownloadState.FAILED -> "Didn't download. Tap to try again"
    DownloadState.CANCELED -> "Canceled. Tap to try again"
}

/** One round button that shows where this song is: ready to get, filling up as it downloads, saved, or failed. */
@Composable
private fun DownloadButton(item: DownloadItem?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val state = item?.state
    val description = when (state) {
        null -> "Download"
        DownloadState.DONE -> "Play"
        DownloadState.FAILED, DownloadState.CANCELED -> "Try again"
        else -> "Downloading"
    }
    val look = when (state) {
        null -> if (enabled) Modifier.border(1.5.dp, Palette.Sunset, CircleShape) else Modifier.border(1.5.dp, Palette.Line, CircleShape)
        DownloadState.DONE -> Modifier.background(Palette.Saved)
        DownloadState.FAILED, DownloadState.CANCELED -> Modifier.border(1.5.dp, Palette.Error, CircleShape)
        else -> Modifier.background(Palette.Plum)
    }
    Box(
        modifier
            .size(46.dp)
            .clip(CircleShape)
            .then(look)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            null -> Icon(Icons.Download, contentDescription = null, tint = if (enabled) Palette.Amber else Palette.Line, modifier = Modifier.size(20.dp))
            DownloadState.DONE -> Icon(Icons.Check, contentDescription = null, tint = Palette.Ink, modifier = Modifier.size(22.dp))
            DownloadState.FAILED, DownloadState.CANCELED -> Icon(Icons.Retry, contentDescription = null, tint = Palette.Error, modifier = Modifier.size(20.dp))
            DownloadState.QUEUED -> CircularProgressIndicator(
                Modifier.size(46.dp),
                color = Palette.Muted,
                strokeWidth = 3.dp,
                trackColor = Palette.Line,
                strokeCap = StrokeCap.Round,
            )
            else -> {
                val p = overallProgress(item!!)
                CircularProgressIndicator(
                    progress = { p },
                    modifier = Modifier.size(46.dp).testTag("progress_ring"),
                    color = Palette.Amber,
                    trackColor = Palette.Line,
                    strokeWidth = 4.dp,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                )
                Text(
                    "${(p * 100).roundToInt()}%",
                    color = Palette.Text,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

/* ---------- Downloads ---------- */

@Composable
private fun DownloadsPane(items: List<DownloadItem>, vm: MainViewModel) {
    if (items.isEmpty()) {
        EmptyState(
            title = "Nothing here yet",
            body = "Songs you download are saved to Music/${MediaSaver.FOLDER} and show up in your music app.",
        )
        return
    }
    val context = LocalContext.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.id }) { d ->
            DownloadCard(
                d,
                onOpen = { open(context, d) },
                onShare = { share(context, d) },
                onCancel = { vm.cancel(d.id) },
                onRetry = { vm.retry(d.id) },
                onRemove = { vm.remove(d.id) },
            )
        }
        if (items.any { !it.isActive }) {
            item(key = "clear") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = vm::clearFinished) { Text("Clear finished", color = Palette.Muted) }
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(
    d: DownloadItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val done = d.state == DownloadState.DONE && d.savedUri != null
    val failed = d.state == DownloadState.FAILED || d.state == DownloadState.CANCELED
    val videoId = YouTubeLinks.extractVideoId(d.url)
    val edge = when {
        done -> Palette.Saved.copy(alpha = 0.35f)
        failed -> Palette.Error.copy(alpha = 0.35f)
        else -> Palette.Line
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.Plum)
            .border(1.dp, edge, RoundedCornerShape(18.dp))
            .clickable(enabled = done, onClick = onOpen)
            .padding(12.dp)
            .testTag("download_item"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Palette.PlumRaised),
                contentAlignment = Alignment.Center,
            ) {
                if (videoId != null) {
                    AsyncImage(
                        model = YouTubeLinks.thumbnailUrl(videoId),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LogoMark(Modifier.width(26.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (d.title.startsWith("http")) "Getting song details" else d.title,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                    color = Palette.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val status = when (d.state) {
                    DownloadState.QUEUED -> "Waiting for the songs before it"
                    DownloadState.PREPARING -> "Finding the audio"
                    DownloadState.DOWNLOADING -> "Downloading"
                    DownloadState.CONVERTING -> if (d.format == AudioFormat.MP3_320) {
                        "Converting to MP3 320 kbps" + (timeLeftText(d.secondsLeft)?.let { ", $it" } ?: "")
                    } else "Finishing up"
                    DownloadState.SAVING -> "Saving to your music"
                    DownloadState.DONE -> "Saved to ${d.savedLocation}/${d.savedName}"
                    DownloadState.FAILED -> d.error ?: "Download failed"
                    DownloadState.CANCELED -> "Canceled"
                }
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (d.state) {
                        DownloadState.FAILED -> Palette.Error
                        DownloadState.DONE -> Palette.Saved
                        else -> Palette.Muted
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dl_status"),
                )
            }
            Spacer(Modifier.width(6.dp))
            when {
                d.isActive -> RoundIcon(Icons.Close, "Cancel download", Palette.Muted, null, onCancel)
                done -> Row {
                    RoundIcon(Icons.Share, "Share", Palette.Muted, null, onShare)
                    Spacer(Modifier.width(4.dp))
                    RoundIcon(Icons.Play, "Play", Palette.OnAmber, Palette.Sunset, onOpen, Modifier.testTag("play"))
                }
                failed -> Row {
                    RoundIcon(Icons.Delete, "Remove", Palette.Muted, null, onRemove)
                    Spacer(Modifier.width(4.dp))
                    RoundIcon(Icons.Retry, "Try again", Palette.Text, SolidColor(Palette.PlumRaised), onRetry)
                }
            }
        }
        if (d.isActive) {
            Spacer(Modifier.height(12.dp))
            if (d.state == DownloadState.QUEUED) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Palette.Muted,
                    trackColor = Palette.Line,
                )
            } else {
                val p = overallProgress(d)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Palette.Line)) {
                        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Palette.Sunset).testTag("progress_bar"))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "${(p * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = Palette.Text,
                        modifier = Modifier.widthIn(min = 36.dp),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(
    icon: ImageVector,
    description: String,
    tint: Color,
    fill: Brush?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(if (fill != null) Modifier.background(fill) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/* ---------- Empty states ---------- */

@Composable
private fun EmptyState(
    title: String,
    body: String,
    ways: List<Pair<ImageVector, String>> = emptyList(),
    lit: Boolean = false,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp).testTag("hint"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // The mark sits in a soft halo when the screen is inviting a first song, and stays quiet otherwise.
        Box(
            Modifier
                .size(112.dp)
                .then(if (lit) Modifier.background(Brush.radialGradient(listOf(Palette.Amber.copy(alpha = 0.16f), Color.Transparent))) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            LogoMark(
                Modifier.width(if (lit) 60.dp else 52.dp),
                brush = if (lit) null else Brush.linearGradient(listOf(Palette.PlumRaised, Palette.Line)),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = Palette.Text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        if (ways.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ways.forEach { (icon, text) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Palette.Plum).border(1.dp, Palette.Line, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = Palette.Lilac, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Text)
                    }
                }
            }
        }
    }
}

/** A faint amber light at the top of the screen, as if from the logo. */
private fun DrawScope.drawTopGlow() {
    drawRect(
        Brush.radialGradient(
            colors = listOf(Palette.Amber.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(size.width * 0.2f, 0f),
            radius = size.width * 0.95f,
        ),
    )
}

/* ---------- Format sheet ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormatSheet(current: AudioFormat, onPick: (AudioFormat) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.Plum) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            Text("Audio format", style = MaterialTheme.typography.titleLarge, color = Palette.Text)
            Spacer(Modifier.height(14.dp))
            FormatOption(
                selected = current == AudioFormat.MP3_320,
                title = "MP3 320 kbps",
                body = "Plays on everything, including car stereos and older players.",
            ) { onPick(AudioFormat.MP3_320) }
            Spacer(Modifier.height(10.dp))
            FormatOption(
                selected = current == AudioFormat.ORIGINAL,
                title = "Original audio",
                body = "YouTube's own file. About half the size, and it sounds the same.",
            ) { onPick(AudioFormat.ORIGINAL) }
            Spacer(Modifier.height(16.dp))
            Text(
                "YouTube's best audio is about 160 kbps, so a 320 kbps MP3 can't add detail. It makes a file every app can play.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
            )
        }
    }
}

@Composable
private fun FormatOption(selected: Boolean, title: String, body: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, if (selected) Palette.Amber else Palette.Line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = Palette.Amber, unselectedColor = Palette.Muted),
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Text)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

/* ---------- Helpers ---------- */

private fun readClipboard(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

private fun open(context: Context, d: DownloadItem) {
    val mime = if (d.savedName?.endsWith(".mp3", true) == true) "audio/mpeg" else "audio/*"
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(d.savedUri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No music player app found", Toast.LENGTH_SHORT).show()
    }
}

private fun share(context: Context, d: DownloadItem) {
    val intent = Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM, d.savedUri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Share ${d.savedName}"))
}
