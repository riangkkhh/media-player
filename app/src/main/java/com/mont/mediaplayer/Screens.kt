package com.mont.mediaplayer

import android.graphics.Bitmap
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.absoluteValue

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val FolderPalette = listOf(Pink, Color(0xFF80D8FF), Color(0xFFFFD180), Color(0xFF69F0AE), Color(0xFFB388FF))
private fun folderColor(path: String): Color = FolderPalette[path.hashCode().absoluteValue % FolderPalette.size]

@Composable
private fun TabItem(icon: ImageVector, label: String, sel: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (sel) 1.2f else 1f, spring(dampingRatio = 0.5f), label = "tabScale")
    val w by animateDpAsState(if (sel) 22.dp else 0.dp, label = "tabW")
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = if (sel) Accent else Dim, modifier = Modifier.size(26.dp).graphicsLayer { scaleX = scale; scaleY = scale })
        Text(label, fontSize = 10.sp, color = if (sel) Accent else Dim, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        Box(Modifier.padding(top = 3.dp).height(3.dp).width(w).background(Accent, RoundedCornerShape(2.dp)))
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
        Icons.Default.MusicNote to "שירים",
        Icons.Default.VideoLibrary to "סרטונים",
        Icons.Default.Favorite to "מועדפים",
        Icons.Default.QueueMusic to "פלייליסטים",
        Icons.Default.History to "אחרונים",
        Icons.Default.TrendingUp to "הכי הרבה"
    )

    AnimatedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🎵 נגן", color = TextC, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showThemes = true }) { Icon(Icons.Default.Palette, null, tint = Accent) }
            }
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp)).background(Glass)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                tabs.forEachIndexed { i, (icon, label) ->
                    TabItem(icon, label, pager.currentPage == i, Modifier.weight(1f)) {
                        scope.launch { pager.animateScrollToPage(i) }
                    }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f), beyondBoundsPageCount = 1) { page ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val off = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - 0.35f * off
                        val sc = 1f - 0.06f * off
                        scaleX = sc
                        scaleY = sc
                    }
                ) {
                    when (page) {
                        0 -> FoldersPage(false, openAudio, { openAudio = it }, play, onMore)
                        1 -> FoldersPage(true, openVideo, { openVideo = it }, play, onMore)
                        2 -> {
                            val all = Store.favorites.mapNotNull { Library.byKey[it] }
                            ItemsPage(
                                listOf("שירים" to all.filter { !it.isVideo }, "סרטונים" to all.filter { it.isVideo }),
                                "עדיין אין מועדפים — לחצו על הלב ♥ ליד שיר או סרטון", play, onMore
                            )
                        }
                        3 -> PlaylistsPage(openPl, { openPl = it }, play, onMore)
                        4 -> {
                            val all = Store.recents.mapNotNull { Library.byKey[it] }
                            ItemsPage(listOf("" to all), "עדיין לא נוגן או נצפה כלום", play, onMore)
                        }
                        else -> {
                            val sorted = Store.counts.entries.sortedByDescending { it.value }
                                .mapNotNull { e -> Library.byKey[e.key]?.let { it to e.value } }
                            ItemsPage(
                                listOf(
                                    "השירים המושמעים ביותר" to sorted.filter { !it.first.isVideo }.take(30).map { it.first },
                                    "הסרטונים הנצפים ביותר" to sorted.filter { it.first.isVideo }.take(30).map { it.first }
                                ),
                                "הסטטיסטיקות יתמלאו ככל שתשמעו ותצפו", play, onMore,
                                badge = { "×${Store.counts[it.key] ?: 0}" }
                            )
                        }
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
                title = { Text("תמונה של \"${t.title}\"") },
                text = { Text("בחרו תמונה מהגלריה כדי להחליף את התמונה. אפשר גם לחזור לתמונה המקורית.") },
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
fun ItemsPage(
    sections: List<Pair<String, List<Item>>>,
    emptyText: String,
    play: (List<Item>, Item) -> Unit,
    onMore: (Item) -> Unit,
    badge: (Item) -> String? = { null },
    extra: (@Composable (Item) -> Unit)? = null
) {
    if (sections.all { it.second.isEmpty() }) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text(emptyText, color = Dim, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp)) {
        sections.forEach { (title, list) ->
            if (list.isNotEmpty()) {
                if (title.isNotEmpty()) {
                    item(key = "h_$title") {
                        Text(
                            title, color = Accent, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    }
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
fun FoldersPage(
    video: Boolean,
    open: String?,
    onOpen: (String?) -> Unit,
    play: (List<Item>, Item) -> Unit,
    onMore: (Item) -> Unit
) {
    val all = Library.items.filter { it.isVideo == video }
    val groups = remember(Library.items, video) {
        all.groupBy { it.folderPath }.toList().sortedBy { it.second.first().folder.lowercase() }
    }
    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text(if (video) "לא נמצאו סרטונים במכשיר" else "לא נמצאו שירים במכשיר", color = Dim)
        }
        return
    }
    if (open == null) {
        val recentItems = Store.recents.mapNotNull { Library.byKey[it] }.filter { it.isVideo == video }.take(3)
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp)) {
            if (recentItems.isNotEmpty()) {
                item(key = "stories") {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Text(
                            "המשך מאיפה שעצרת", color = Accent, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            items(recentItems, key = { it.key }) { r ->
                                Column(
                                    Modifier.width(80.dp).clickable { play(recentItems, r) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        Modifier.size(72.dp)
                                            .border(3.dp, Brush.sweepGradient(listOf(Pink, Accent, Color(0xFF80D8FF), Pink)), CircleShape)
                                            .padding(5.dp)
                                    ) { Thumb(r, Modifier.fillMaxSize(), corner = 100.dp) }
                                    Text(
                                        r.title, color = TextC, fontSize = 10.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "hint") {
                Text(
                    "💡 לחיצה כפולה על תיקייה כדי לפתוח אותה", color = Dim, fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            items(groups, key = { it.first }) { (path, list) ->
                val fc = folderColor(path)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(fc.copy(alpha = 0.35f), Glass)))
                        .combinedClickable(onClick = {}, onDoubleClick = { onOpen(path) })
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Folder, null, tint = fc, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(list.first().folder, color = TextC, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${list.size} " + if (video) "סרטונים" else "שירים", color = Dim, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.ChevronLeft, null, tint = Dim)
                }
            }
        }
    } else {
        val list = groups.firstOrNull { it.first == open }?.second ?: emptyList()
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Default.ArrowBack, null, tint = TextC) }
                Text(list.firstOrNull()?.folder ?: "", color = TextC, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!video && list.isNotEmpty()) {
                    IconButton(onClick = { play(list, list.first()) }) { Icon(Icons.Default.PlayArrow, null, tint = Accent) }
                }
            }
            ItemsPage(listOf("" to list), "", play, onMore)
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
            Button(onClick = { showNew = true }, modifier = Modifier.padding(12.dp)) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("פלייליסט חדש")
            }
            if (Store.playlists.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                    Text("אין פלייליסטים עדיין", color = Dim)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 110.dp)) {
                    items(Store.playlists.keys.sorted(), key = { it }) { name ->
                        val count = Store.playlists[name]?.size ?: 0
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
                                .background(Glass).clickable { onOpen(name) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.QueueMusic, null, tint = Accent, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name, color = TextC, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$count פריטים", color = Dim, fontSize = 12.sp)
                            }
                            IconButton(onClick = { Store.deletePlaylist(name) }) {
                                Icon(Icons.Default.Delete, null, tint = Dim)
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
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Default.ArrowBack, null, tint = TextC) }
                Text(open, color = TextC, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (list.isNotEmpty()) {
                    IconButton(onClick = { play(list, list.first()) }) { Icon(Icons.Default.PlayArrow, null, tint = Accent) }
                }
            }
            ItemsPage(
                listOf("" to list), "הפלייליסט ריק — הוסיפו שירים דרך התפריט ⋮ ליד כל שיר", play, onMore,
                extra = { it2 ->
                    IconButton(onClick = { Store.removeFromPlaylist(open, it2.key) }) {
                        Icon(Icons.Default.Close, null, tint = Dim)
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
            delay(500)
        }
    }
    Column(
        Modifier.padding(10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(CardC).clickable(onClick = open)
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(item, Modifier.size(46.dp), corner = 12.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = TextC, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(item.artist.ifBlank { item.folder }, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { Pb.toggle() }) {
                Icon(if (Pb.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = TextC, modifier = Modifier.size(30.dp))
            }
            IconButton(onClick = { Pb.controller?.seekToNextMediaItem() }) {
                Icon(Icons.Default.SkipNext, null, tint = TextC)
            }
        }
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = Accent, trackColor = Color.Transparent
        )
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) Color.White else Color(0x33FFFFFF))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(text, color = if (selected) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun FullPlayer(item: Item, onClose: () -> Unit, onAdd: (Item) -> Unit) {
    val ctx = LocalContext.current
    val c = Pb.controller
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var showEq by remember { mutableStateOf(false) }
    var dx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(c, item.key) {
        while (true) {
            if (c != null) { pos = c.currentPosition; dur = maxOf(0L, c.duration) }
            delay(400)
        }
    }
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
    val base by animateColorAsState(target, tween(900), label = "dom")
    val white = Color.White
    val faint = Color(0x88FFFFFF)
    val sliderColors = SliderDefaults.colors(
        thumbColor = white, activeTrackColor = white, inactiveTrackColor = Color(0x44FFFFFF)
    )
    val isFav = Store.favorites.contains(item.key)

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
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, null, tint = white, modifier = Modifier.size(32.dp)) }
                Text("מנגן עכשיו", Modifier.weight(1f), textAlign = TextAlign.Center, color = faint)
                IconButton(onClick = { Store.toggleFav(item.key) }) {
                    Icon(if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = if (isFav) Pink else white)
                }
            }
            Spacer(Modifier.height(10.dp))

            // square art: tap = play/pause, double tap = like, long press = change image, swipe = next/previous
            Thumb(
                item,
                Modifier.fillMaxWidth().aspectRatio(1f)
                    .shadow(20.dp, RoundedCornerShape(28.dp))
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
                px = 900, corner = 28.dp
            )
            Spacer(Modifier.height(18.dp))
            Text(item.title, color = white, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(item.artist.ifBlank { item.folder }, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Visualizer(Pb.isPlaying, white, Modifier.fillMaxWidth().height(44.dp))
            Spacer(Modifier.height(6.dp))

            Slider(
                value = drag ?: pos.toFloat(),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { c?.seekTo(it.toLong()) }; drag = null },
                valueRange = 0f..maxOf(dur, 1L).toFloat(),
                colors = sliderColors
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt((drag ?: pos.toFloat()).toLong()), color = faint, fontSize = 12.sp)
                Text(fmt(dur), color = faint, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c?.seekToPreviousMediaItem() }) { Icon(Icons.Default.SkipPrevious, null, tint = white, modifier = Modifier.size(34.dp)) }
                IconButton(onClick = { c?.seekTo(((c.currentPosition) - 10_000).coerceAtLeast(0)) }) { Icon(Icons.Default.Replay10, null, tint = white, modifier = Modifier.size(32.dp)) }
                FilledIconButton(
                    onClick = { Pb.toggle() }, modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Icon(if (Pb.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(40.dp))
                }
                IconButton(onClick = { c?.seekTo(((c.currentPosition) + 10_000).coerceAtMost(maxOf(0L, c.duration))) }) { Icon(Icons.Default.Forward10, null, tint = white, modifier = Modifier.size(32.dp)) }
                IconButton(onClick = { c?.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, null, tint = white, modifier = Modifier.size(34.dp)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c?.shuffleModeEnabled = !Pb.shuffle }) {
                    Icon(Icons.Default.Shuffle, null, tint = if (Pb.shuffle) white else faint)
                }
                IconButton(onClick = {
                    c?.repeatMode = when (Pb.repeat) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }) {
                    Icon(
                        if (Pb.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, null,
                        tint = if (Pb.repeat != Player.REPEAT_MODE_OFF) white else faint
                    )
                }
                IconButton(onClick = { onAdd(item) }) { Icon(Icons.Default.PlaylistAdd, null, tint = white) }
                IconButton(onClick = { Actions.edit(item) }) { Icon(Icons.Default.Edit, null, tint = white) }
                IconButton(onClick = { showEq = !showEq }) {
                    Icon(Icons.Default.Equalizer, null, tint = if (showEq) white else faint)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, null, tint = faint)
                SPEEDS.forEach { sp ->
                    Pill(fmtSpeed(sp), kotlin.math.abs(Pb.speed - sp) < 0.01f) { c?.setPlaybackSpeed(sp) }
                }
            }
            if (showEq) {
                Spacer(Modifier.height(12.dp))
                if (!Eq.available || Eq.levels.isEmpty()) {
                    Text("האקוולייזר אינו זמין במכשיר זה", color = faint)
                } else {
                    Eq.levels.forEachIndexed { i, lv ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${Eq.freqs.getOrNull(i) ?: 0}Hz", color = faint, fontSize = 12.sp, modifier = Modifier.width(64.dp))
                            Slider(
                                value = lv.toFloat(),
                                onValueChange = { Eq.set(i, it.toInt()) },
                                valueRange = Eq.min.toFloat()..Eq.max.toFloat(),
                                colors = sliderColors
                            )
                        }
                    }
                }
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
