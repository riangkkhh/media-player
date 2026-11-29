package com.mont.mediaplayer

import android.graphics.Bitmap
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
private fun TabItem(icon: ImageVector, label: String, sel: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val w by animateDpAsState(if (sel) 24.dp else 0.dp, label = "tabW")
    Column(
        modifier.clickable(onClick = onClick).padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = if (sel) Accent else Dim, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, color = if (sel) Accent else Dim, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.height(2.dp).width(w).background(Accent))
    }
}

@Composable
fun Main() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        Pb.connect(ctx)
        Library.set(withContext(Dispatchers.IO) { Library.scan(ctx) })
    }
    val pager = rememberPagerState { 6 }
    var showPlayer by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<Triple<List<Item>, Int, Boolean>?>(null) }
    var plTarget by remember { mutableStateOf<Item?>(null) }
    var editTarget by remember { mutableStateOf<Item?>(null) }
    var coverTarget by remember { mutableStateOf<Item?>(null) }
    var pickFor by remember { mutableStateOf<Item?>(null) }
    var showThemes by remember { mutableStateOf(false) }
    var openAudio by remember { mutableStateOf<String?>(null) }
    var openVideo by remember { mutableStateOf<String?>(null) }
    var openPl by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val t = pickFor
        pickFor = null
        if (uri != null && t != null) {
            scope.launch {
                withContext(Dispatchers.IO) { Covers.save(ctx, t.key, uri) }
                Covers.bump(t.key)
            }
        }
    }
    SideEffect {
        Actions.cover = { coverTarget = it }
        Actions.edit = { editTarget = it }
    }

    val canBack = (pager.currentPage == 0 && openAudio != null) ||
        (pager.currentPage == 1 && openVideo != null) ||
        (pager.currentPage == 3 && openPl != null)
    BackHandler(canBack) {
        when (pager.currentPage) {
            0 -> { openAudio = null }
            1 -> { openVideo = null }
            3 -> { openPl = null }
            else -> { }
        }
    }

    val play: (List<Item>, Item) -> Unit = { list, it ->
        val same = list.filter { x -> x.isVideo == it.isVideo }
        val idx = same.indexOf(it).coerceAtLeast(0)
        if (it.isVideo) video = Triple(same, idx, true) else Pb.play(same, idx)
    }
    val onMore: (Item) -> Unit = { plTarget = it }

    val tabs: List<Pair<ImageVector, String>> = listOf(
        Icons.Outlined.MusicNote to "שירים",
        Icons.Outlined.VideoLibrary to "סרטונים",
        Icons.Outlined.FavoriteBorder to "מועדפים",
        Icons.Outlined.QueueMusic to "פלייליסטים",
        Icons.Outlined.History to "אחרונים",
        Icons.Outlined.TrendingUp to "הכי הרבה"
    )

    AppBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("הספרייה", color = TextC, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showThemes = true }) {
                    Icon(Icons.Outlined.Palette, null, tint = TextC, modifier = Modifier.size(24.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                tabs.forEachIndexed { i, (icon, label) ->
                    TabItem(icon, label, pager.currentPage == i, Modifier.weight(1f)) {
                        scope.launch { pager.animateScrollToPage(i) }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            HorizontalPager(pager, Modifier.weight(1f), beyondBoundsPageCount = 1) { page ->
                when (page) {
                    0 -> FoldersPage(false, openAudio, { openAudio = it }, play, onMore)
                    1 -> FoldersPage(true, openVideo, { openVideo = it }, play, onMore)
                    2 -> {
                        val all = Store.favorites.mapNotNull { Library.byKey[it] }
                        ItemsPage(
                            listOf("שירים" to all.filter { !it.isVideo }, "סרטונים" to all.filter { it.isVideo }),
                            "אין מועדפים עדיין", "סמנו לב ליד שיר או סרטון כדי להוסיף אותו לכאן", play, onMore
                        )
                    }
                    3 -> PlaylistsPage(openPl, { openPl = it }, play, onMore)
                    4 -> {
                        val all = Store.recents.mapNotNull { Library.byKey[it] }
                        ItemsPage(listOf("" to all), "עדיין לא נוגן כלום", "הפריטים שנוגנו לאחרונה יופיעו כאן", play, onMore)
                    }
                    else -> {
                        val sorted = Store.counts.entries.sortedByDescending { it.value }
                            .mapNotNull { e -> Library.byKey[e.key]?.let { it to e.value } }
                        ItemsPage(
                            listOf(
                                "שירים מושמעים" to sorted.filter { !it.first.isVideo }.take(30).map { it.first },
                                "סרטונים נצפים" to sorted.filter { it.first.isVideo }.take(30).map { it.first }
                            ),
                            "אין נתונים עדיין", "הסטטיסטיקה תתעדכן ככל שתשמעו ותצפו", play, onMore,
                            badge = { "×${Store.counts[it.key] ?: 0}" }
                        )
                    }
                }
            }
        }

        val cur = Pb.currentKey?.let { Library.byKey[it] }
        if (cur != null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                MiniPlayer(cur) { showPlayer = true }
            }
        }
        if (showPlayer && cur != null) {
            BackHandler { showPlayer = false }
            FullPlayer(cur, onClose = { showPlayer = false }, onAdd = { plTarget = it })
        }
        video?.let { (list, idx, reels) ->
            if (reels) {
                ReelsScreen(
                    list, idx,
                    onClose = { video = null },
                    onClassic = { i -> video = Triple(list, i, false) },
                    onAdd = { plTarget = it }
                )
            } else {
                VideoScreen(list, idx) { video = null }
            }
        }
        plTarget?.let { AddToPlaylistDialog(it) { plTarget = null } }
        editTarget?.let { EditItemDialog(it) { editTarget = null } }
        if (showThemes) ThemeDialog { showThemes = false }
        coverTarget?.let { t ->
            AlertDialog(
                onDismissRequest = { coverTarget = null },
                title = { Text("החלפת תמונה") },
                text = { Text("בחרו תמונה מהגלריה עבור \u201c${t.title}\u201d. אפשר גם לחזור לתמונה המקורית.") },
                confirmButton = {
                    TextButton(onClick = {
                        pickFor = t
                        coverTarget = null
                        picker.launch("image/*")
                    }) { Text("בחר תמונה") }
                },
                dismissButton = {
                    Row {
                        if (Covers.has(t.key)) {
                            TextButton(onClick = { Covers.reset(t.key); coverTarget = null }) { Text("אפס") }
                        }
                        TextButton(onClick = { coverTarget = null }) { Text("ביטול") }
                    }
                }
            )
        }
    }
}

@Composable
private fun EmptyState(title: String, sub: String) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = TextC, fontWeight = FontWeight.Medium, fontSize = 16.sp, textAlign = TextAlign.Center)
        if (sub.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(sub, color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun ItemsPage(
    sections: List<Pair<String, List<Item>>>,
    emptyTitle: String,
    emptySub: String,
    play: (List<Item>, Item) -> Unit,
    onMore: (Item) -> Unit,
    badge: (Item) -> String? = { null },
    extra: (@Composable (Item) -> Unit)? = null
) {
    if (sections.all { it.second.isEmpty() }) {
        EmptyState(emptyTitle, emptySub)
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 12.dp, top = 0.dp, bottom = 110.dp)) {
        sections.forEach { (title, list) ->
            if (list.isNotEmpty()) {
                if (title.isNotEmpty()) {
                    item(key = "h_$title") { SectionHeader(title, list.size) }
                }
                items(list, key = { it.key }) { row ->
                    ItemRow(
                        row, badge(row), onClick = { play(list, row) }, onMore = { onMore(row) },
                        extra = if (extra != null) ({ extra(row) }) else null
                    )
                }
            }
        }
    }
}

@Composable
private fun OutlineRow(
    icon: ImageVector,
    title: String,
    sub: String,
    modifier: Modifier,
    trailing: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).border(1.dp, Line, shape)
            .then(modifier).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Line, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Accent, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextC, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Dim, fontSize = 12.sp)
        }
        trailing()
    }
}

@Composable
fun FoldersPage(
    video: Boolean,
    open: String?,
    onOpen: (String?) -> Unit,
    play: (List<Item>, Item) -> Unit,
    onMore: (Item) -> Unit
) {
    val all = remember(Library.items, video) { Library.items.filter { it.isVideo == video } }
    val groups = remember(all) {
        all.groupBy { it.folderPath }.toList().sortedBy { it.second.first().folder.lowercase() }
    }
    if (all.isEmpty()) {
        EmptyState(if (video) "לא נמצאו סרטונים" else "לא נמצאו שירים", "הוסיפו קבצים למכשיר והם יופיעו כאן")
        return
    }
    if (open == null) {
        val recentItems = Store.recents.mapNotNull { Library.byKey[it] }.filter { it.isVideo == video }.take(3)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 110.dp)) {
            if (recentItems.isNotEmpty()) {
                item(key = "recent_h") { SectionHeader("המשך האזנה") }
                item(key = "recent") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        recentItems.forEach { r ->
                            val shape = RoundedCornerShape(14.dp)
                            Column(
                                Modifier.weight(1f).clip(shape).border(1.dp, Line, shape)
                                    .clickable { play(recentItems, r) }.padding(8.dp)
                            ) {
                                Thumb(r, Modifier.fillMaxWidth().aspectRatio(1f), px = 240, corner = 8.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(r.title, color = TextC, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(fmt(r.durationMs), color = Dim, fontSize = 10.sp)
                            }
                        }
                        repeat(3 - recentItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            item(key = "folders_h") { SectionHeader("תיקיות", groups.size, "לחיצה כפולה לפתיחה") }
            items(groups, key = { it.first }) { (path, list) ->
                OutlineRow(
                    Icons.Outlined.Folder, list.first().folder,
                    "${list.size} " + if (video) "סרטונים" else "שירים",
                    Modifier.combinedClickable(onClick = {}, onDoubleClick = { onOpen(path) })
                ) { Icon(Icons.Outlined.ChevronLeft, null, tint = Dim) }
            }
        }
    } else {
        val list = groups.firstOrNull { it.first == open }?.second ?: emptyList()
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Outlined.ArrowBack, null, tint = TextC) }
                Text(list.firstOrNull()?.folder ?: "", color = TextC, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!video && list.isNotEmpty()) {
                    IconButton(onClick = { play(list, list.first()) }) { Icon(Icons.Outlined.PlayArrow, null, tint = Accent) }
                }
            }
            ItemsPage(listOf("" to list), "התיקייה ריקה", "", play, onMore)
        }
    }
}

@Composable
fun PlaylistsPage(
    open: String?,
    onOpen: (String?) -> Unit,
    play: (List<Item>, Item) -> Unit,
    onMore: (Item) -> Unit
) {
    var showNew by remember { mutableStateOf(false) }
    if (showNew) NewPlaylistDialog({ showNew = false }) { showNew = false }

    if (open == null) {
        Column(Modifier.fillMaxSize()) {
            OutlinedButton(onClick = { showNew = true }, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp)) {
                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("פלייליסט חדש")
            }
            if (Store.playlists.isEmpty()) {
                EmptyState("אין פלייליסטים", "צרו פלייליסט והוסיפו אליו שירים דרך התפריט ⋮")
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp)) {
                    items(Store.playlists.keys.sorted(), key = { it }) { name ->
                        val count = Store.playlists[name]?.size ?: 0
                        OutlineRow(Icons.Outlined.QueueMusic, name, "$count פריטים", Modifier.clickable { onOpen(name) }) {
                            IconButton(onClick = { Store.deletePlaylist(name) }) {
                                Icon(Icons.Outlined.Delete, null, tint = Dim, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }
    } else {
        val list = (Store.playlists[open] ?: emptyList()).mapNotNull { Library.byKey[it] }
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Outlined.ArrowBack, null, tint = TextC) }
                Text(open, color = TextC, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (list.isNotEmpty()) {
                    IconButton(onClick = { play(list, list.first()) }) { Icon(Icons.Outlined.PlayArrow, null, tint = Accent) }
                }
            }
            ItemsPage(
                listOf("" to list), "הפלייליסט ריק", "הוסיפו שירים דרך התפריט ⋮ ליד כל שיר", play, onMore,
                extra = { it2 ->
                    IconButton(onClick = { Store.removeFromPlaylist(open, it2.key) }) {
                        Icon(Icons.Outlined.Close, null, tint = Dim, modifier = Modifier.size(22.dp))
                    }
                }
            )
        }
    }
}

@Composable
fun MiniPlayer(item: Item, open: () -> Unit) {
    var frac by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Pb.controller, item.key) {
        while (true) {
            val c = Pb.controller
            if (c != null) {
                val d = c.duration
                frac = if (d > 0) (c.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
            }
            delay(600)
        }
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(shape)
            .background(SurfaceC).border(1.dp, Line, shape).clickable(onClick = open)
    ) {
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = Accent, trackColor = Line
        )
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(item, Modifier.size(44.dp), corner = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = TextC, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Text(item.artist.ifBlank { item.folder }, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { Pb.toggle() }) {
                Icon(if (Pb.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null, tint = TextC, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = { Pb.controller?.seekToNextMediaItem() }) {
                Icon(Icons.Outlined.SkipNext, null, tint = TextC, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .border(1.dp, if (selected) Color.White else Color(0x55FFFFFF), shape)
            .background(if (selected) Color(0x26FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text, color = if (selected) Color.White else Color(0xAAFFFFFF), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** Owns its own polling so the rest of the player doesn't recompose every tick. */
@Composable
private fun SeekBar(key: String, colors: SliderColors) {
    val c = Pb.controller
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(c, key) {
        while (true) {
            if (c != null) { pos = c.currentPosition; dur = maxOf(0L, c.duration) }
            delay(400)
        }
    }
    Column {
        Slider(
            value = drag ?: pos.toFloat(),
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { c?.seekTo(it.toLong()) }; drag = null },
            valueRange = 0f..maxOf(dur, 1L).toFloat(),
            colors = colors
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt((drag ?: pos.toFloat()).toLong()), color = Color(0x99FFFFFF), fontSize = 12.sp)
            Text(fmt(dur), color = Color(0x99FFFFFF), fontSize = 12.sp)
        }
    }
}

@Composable
private fun EqPanel(colors: SliderColors) {
    val faint = Color(0x99FFFFFF)
    if (!Eq.available || Eq.levels.isEmpty()) {
        Text("האקוולייזר אינו זמין במכשיר זה", color = faint)
        return
    }
    Eq.levels.forEachIndexed { i, lv ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${Eq.freqs.getOrNull(i) ?: 0}Hz", color = faint, fontSize = 12.sp, modifier = Modifier.width(64.dp))
            Slider(
                value = lv.toFloat(),
                onValueChange = { Eq.set(i, it.toInt()) },
                valueRange = Eq.min.toFloat()..Eq.max.toFloat(),
                colors = colors
            )
        }
    }
}

@Composable
fun FullPlayer(item: Item, onClose: () -> Unit, onAdd: (Item) -> Unit) {
    val ctx = LocalContext.current
    val c = Pb.controller
    var showEq by remember { mutableStateOf(false) }
    var dx by remember { mutableFloatStateOf(0f) }
    val art by produceState<Bitmap?>(null, item.key, Covers.version) {
        value = withContext(Dispatchers.IO) { Art.load(ctx, item, 900) }
    }
    val target = remember(art) {
        val a = art
        if (a == null) Color(0xFF2A2750) else {
            val d = dominant(a)
            if (d.luminance() > 0.4f) lerp(d, Color.Black, 0.55f) else lerp(d, Color.Black, 0.15f)
        }
    }
    val base by animateColorAsState(target, tween(700), label = "dom")
    val white = Color.White
    val faint = Color(0x99FFFFFF)
    val sliderColors = SliderDefaults.colors(
        thumbColor = white, activeTrackColor = white, inactiveTrackColor = Color(0x44FFFFFF)
    )
    val isFav = Store.favSet.contains(item.key)

    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(base, lerp(base, Color.Black, 0.5f))))
        }
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Outlined.KeyboardArrowDown, null, tint = white, modifier = Modifier.size(30.dp)) }
                Text("מנגן עכשיו", Modifier.weight(1f), textAlign = TextAlign.Center, color = faint, fontSize = 13.sp, letterSpacing = 0.4.sp)
                IconButton(onClick = { Store.toggleFav(item.key) }) {
                    Icon(if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, null, tint = if (isFav) Pink else white)
                }
            }
            Spacer(Modifier.height(10.dp))

            // square art: tap = play/pause, double tap = like, long press = change image, swipe = next/previous
            Thumb(
                item,
                Modifier.fillMaxWidth().aspectRatio(1f)
                    .pointerInput(item.key, c) {
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f },
                            onDragEnd = {
                                if (dx > 140f) c?.seekToPreviousMediaItem()
                                else if (dx < -140f) c?.seekToNextMediaItem()
                            },
                            onDragCancel = { dx = 0f }
                        ) { _, d -> dx += d }
                    }
                    .pointerInput(item.key) {
                        detectTapGestures(
                            onTap = { Pb.toggle() },
                            onDoubleTap = { Store.toggleFav(item.key) },
                            onLongPress = { Actions.cover(item) }
                        )
                    },
                px = 900, corner = 22.dp
            )
            Spacer(Modifier.height(22.dp))
            Text(item.title, color = white, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text(item.artist.ifBlank { item.folder }, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))

            SeekBar(item.key, sliderColors)
            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c?.seekToPreviousMediaItem() }) { Icon(Icons.Outlined.SkipPrevious, null, tint = white, modifier = Modifier.size(32.dp)) }
                IconButton(onClick = { c?.seekTo(((c.currentPosition) - 10_000).coerceAtLeast(0)) }) { Icon(Icons.Outlined.Replay10, null, tint = white, modifier = Modifier.size(30.dp)) }
                Box(
                    Modifier.size(68.dp).clip(CircleShape).border(1.5.dp, white, CircleShape).clickable { Pb.toggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (Pb.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null, tint = white, modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = { c?.seekTo(((c.currentPosition) + 10_000).coerceAtMost(maxOf(0L, c.duration))) }) { Icon(Icons.Outlined.Forward10, null, tint = white, modifier = Modifier.size(30.dp)) }
                IconButton(onClick = { c?.seekToNextMediaItem() }) { Icon(Icons.Outlined.SkipNext, null, tint = white, modifier = Modifier.size(32.dp)) }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c?.shuffleModeEnabled = !Pb.shuffle }) {
                    Icon(Icons.Outlined.Shuffle, null, tint = if (Pb.shuffle) white else faint)
                }
                IconButton(onClick = {
                    c?.repeatMode = when (Pb.repeat) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }) {
                    Icon(
                        if (Pb.repeat == Player.REPEAT_MODE_ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat, null,
                        tint = if (Pb.repeat != Player.REPEAT_MODE_OFF) white else faint
                    )
                }
                IconButton(onClick = { onAdd(item) }) { Icon(Icons.Outlined.PlaylistAdd, null, tint = white) }
                IconButton(onClick = { Actions.edit(item) }) { Icon(Icons.Outlined.Edit, null, tint = white) }
                IconButton(onClick = { showEq = !showEq }) {
                    Icon(Icons.Outlined.Equalizer, null, tint = if (showEq) white else faint)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, null, tint = faint)
                SPEEDS.forEach { sp ->
                    Pill(fmtSpeed(sp), kotlin.math.abs(Pb.speed - sp) < 0.01f) { c?.setPlaybackSpeed(sp) }
                }
            }
            if (showEq) {
                Spacer(Modifier.height(14.dp))
                EqPanel(sliderColors)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun VideoScreen(list: List<Item>, start: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var overlay by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var title by remember { mutableStateOf(list[start].title) }

    val exo = remember {
        ExoPlayer.Builder(ctx)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build().apply {
                setMediaItems(
                    list.map {
                        MediaItem.Builder().setMediaId(it.key).setUri(it.uri)
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build()).build()
                    }, start, 0L
                )
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(Unit) {
        Pb.controller?.pause()
        Store.markPlayed(list[start].key)
        val l = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != null) {
                    title = mediaItem.mediaMetadata.title?.toString() ?: ""
                    if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) Store.markPlayed(mediaItem.mediaId)
                }
            }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l); exo.release() }
    }
    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    player = exo
                    setShowRewindButton(true)
                    setShowFastForwardButton(true)
                    setShowNextButton(list.size > 1)
                    setShowPreviousButton(list.size > 1)
                    controllerShowTimeoutMs = 3000
                    keepScreenOn = true
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                        overlay = v == View.VISIBLE
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(overlay, Modifier.align(Alignment.TopStart)) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
                Text(title, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = {
                    val next = SPEEDS[(SPEEDS.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f } + 1) % SPEEDS.size]
                    speed = next
                    exo.setPlaybackSpeed(next)
                }) { Text(fmtSpeed(speed), color = Accent, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
