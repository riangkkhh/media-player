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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
private fun TabText(label: String, sel: Boolean, onClick: () -> Unit) {
    val w by animateDpAsState(if (sel) 20.dp else 0.dp, label = "tabW")
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label, fontSize = 15.sp, maxLines = 1, softWrap = false,
            color = if (sel) TextC else Dim, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
        )
        Spacer(Modifier.height(5.dp))
        Box(Modifier.height(3.dp).width(w).clip(RoundedCornerShape(2.dp)).background(Accent))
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
    val pager = rememberPagerState { 9 }
    val tabState = rememberLazyListState()
    var showPlayer by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showIdentify by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showThemes by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<Triple<List<Item>, Int, Boolean>?>(null) }
    var plTarget by remember { mutableStateOf<Item?>(null) }
    var editTarget by remember { mutableStateOf<Item?>(null) }
    var coverTarget by remember { mutableStateOf<Item?>(null) }
    var pickFor by remember { mutableStateOf<Item?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var openAlbum by remember { mutableStateOf<String?>(null) }
    var openArtist by remember { mutableStateOf<String?>(null) }
    var openVid by remember { mutableStateOf<String?>(null) }
    var openPl by remember { mutableStateOf<String?>(null) }

    val audio = remember(Library.items) { Library.items.filter { !it.isVideo } }
    val videos = remember(Library.items) { Library.items.filter { it.isVideo } }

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
    LaunchedEffect(pager.currentPage) {
        tabState.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0))
    }

    val canBack = when (pager.currentPage) {
        0 -> openFolder != null
        2 -> openAlbum != null
        3 -> openArtist != null
        4 -> openPl != null
        5 -> openVid != null
        else -> false
    }
    BackHandler(canBack) {
        when (pager.currentPage) {
            0 -> { openFolder = null }
            2 -> { openAlbum = null }
            3 -> { openArtist = null }
            4 -> { openPl = null }
            5 -> { openVid = null }
            else -> { }
        }
    }

    val play: (List<Item>, Item) -> Unit = { list, it ->
        val same = list.filter { x -> x.isVideo == it.isVideo }
        val idx = same.indexOf(it).coerceAtLeast(0)
        if (it.isVideo) video = Triple(same, idx, true) else Pb.play(same, idx)
    }
    val onMore: (Item) -> Unit = { plTarget = it }

    val tabs = listOf("תיקיות", "שירים", "אלבומים", "אמנים", "פלייליסטים", "סרטונים", "מועדפים", "נפוצים", "אחרונים")

    AppBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("הספרייה", color = TextC, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showSearch = true }) {
                    Icon(Icons.Outlined.Search, null, tint = TextC, modifier = Modifier.size(24.dp))
                }
                Box(
                    Modifier.padding(horizontal = 4.dp).size(40.dp).clip(CircleShape)
                        .background(Accent.copy(alpha = 0.16f)).clickable { showIdentify = true },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Mic, null, tint = Accent, modifier = Modifier.size(22.dp)) }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Outlined.MoreVert, null, tint = TextC, modifier = Modifier.size(24.dp))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("ערכת נושא") },
                            leadingIcon = { Icon(Icons.Outlined.Palette, null) },
                            onClick = { showMenu = false; showThemes = true }
                        )
                        DropdownMenuItem(
                            text = { Text("טיימר שינה") },
                            leadingIcon = { Icon(Icons.Outlined.Bedtime, null) },
                            onClick = { showMenu = false; showSleep = true }
                        )
                        DropdownMenuItem(
                            text = { Text("תור ניגון") },
                            leadingIcon = { Icon(Icons.Outlined.QueueMusic, null) },
                            onClick = { showMenu = false; showQueue = true }
                        )
                    }
                }
            }
            LazyRow(
                state = tabState,
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                itemsIndexed(tabs) { i, label ->
                    TabText(label, pager.currentPage == i) { scope.launch { pager.animateScrollToPage(i) } }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            HorizontalPager(pager, Modifier.weight(1f), beyondBoundsPageCount = 1) { page ->
                when (page) {
                    0 -> GroupsPage(
                        audio, { it.folderPath }, { it.folder }, Icons.Outlined.Folder, "שירים",
                        openFolder, { openFolder = it }, play, onMore
                    )
                    1 -> TracksPage(audio, play, onMore)
                    2 -> GroupsPage(
                        audio, { it.album.ifBlank { "ללא אלבום" } }, { it.album.ifBlank { "ללא אלבום" } },
                        Icons.Outlined.Album, "שירים", openAlbum, { openAlbum = it }, play, onMore
                    )
                    3 -> GroupsPage(
                        audio, { it.artist.ifBlank { "אמן לא ידוע" } }, { it.artist.ifBlank { "אמן לא ידוע" } },
                        Icons.Outlined.Person, "שירים", openArtist, { openArtist = it }, play, onMore
                    )
                    4 -> PlaylistsPage(openPl, { openPl = it }, play, onMore)
                    5 -> GroupsPage(
                        videos, { it.folderPath }, { it.folder }, Icons.Outlined.VideoLibrary, "סרטונים",
                        openVid, { openVid = it }, play, onMore
                    )
                    6 -> {
                        val all = Store.favorites.mapNotNull { Library.byKey[it] }
                        ItemsPage(
                            listOf("שירים" to all.filter { !it.isVideo }, "סרטונים" to all.filter { it.isVideo }),
                            "אין מועדפים עדיין", "סמנו לב ליד שיר או סרטון כדי להוסיף אותו לכאן", play, onMore
                        )
                    }
                    7 -> {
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
                    else -> {
                        val all = Store.recents.mapNotNull { Library.byKey[it] }
                        ItemsPage(listOf("" to all), "עדיין לא נוגן כלום", "הפריטים שנוגנו לאחרונה יופיעו כאן", play, onMore)
                    }
                }
            }
        }

        val cur = Pb.currentKey?.let { Library.byKey[it] }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            AnimatedVisibility(
                visible = cur != null,
                enter = slideInVertically(tween(260)) { it } + fadeIn(),
                exit = fadeOut()
            ) {
                if (cur != null) MiniPlayer(cur, onOpen = { showPlayer = true }, onQueue = { showQueue = true })
            }
        }
        BackHandler(showPlayer) { showPlayer = false }
        AnimatedVisibility(
            visible = showPlayer && cur != null,
            enter = slideInVertically(tween(300)) { it },
            exit = slideOutVertically(tween(250)) { it }
        ) {
            if (cur != null) {
                FullPlayer(
                    cur, onClose = { showPlayer = false }, onAdd = { plTarget = it },
                    onQueue = { showQueue = true }, onSleep = { showSleep = true }
                )
            }
        }
        if (showQueue) {
            BackHandler { showQueue = false }
            QueueScreen { showQueue = false }
        }
        if (showSearch) {
            BackHandler { showSearch = false }
            SearchScreen({ showSearch = false }, play, onMore)
        }
        if (showIdentify) {
            IdentifyScreen(
                onClose = { showIdentify = false },
                onPlay = { item ->
                    showIdentify = false
                    play(audio, item)
                }
            )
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
        if (showSleep) SleepDialog { showSleep = false }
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
        Text(title, color = TextC, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center)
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
    LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 0.dp, bottom = 120.dp)) {
        sections.forEach { (title, list) ->
            if (list.isNotEmpty()) {
                if (title.isNotEmpty()) {
                    item(key = "h_$title") { SectionTitle(title, list.size) }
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
fun TracksPage(audio: List<Item>, play: (List<Item>, Item) -> Unit, onMore: (Item) -> Unit) {
    if (audio.isEmpty()) {
        EmptyState("לא נמצאו שירים", "הוסיפו קבצי שמע למכשיר והם יופיעו כאן")
        return
    }
    val recents = Store.recents.mapNotNull { Library.byKey[it] }.filter { !it.isVideo }.take(3)
    LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 120.dp)) {
        if (recents.isNotEmpty()) {
            item(key = "cont") {
                Column(Modifier.padding(end = 4.dp)) {
                    Text("המשך האזנה", color = TextC, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        recents.forEach { r ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Surface2C)
                                    .clickable { play(recents, r) }.padding(8.dp)
                            ) {
                                Thumb(r, Modifier.fillMaxWidth().aspectRatio(1f), px = 240, corner = 12.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(r.title, color = TextC, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(fmt(r.durationMs), color = Dim, fontSize = 10.sp)
                            }
                        }
                        repeat(3 - recents.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        item(key = "actions") {
            Row(Modifier.padding(start = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("נגן הכל", Icons.Filled.PlayArrow, true) { play(audio, audio.first()) }
                PillButton("ערבב", Icons.Outlined.Shuffle, false) { Pb.play(audio.shuffled(), 0) }
            }
        }
        item(key = "title") { SectionTitle("כל השירים", audio.size) }
        items(audio, key = { it.key }) { row ->
            ItemRow(row, null, onClick = { play(audio, row) }, onMore = { onMore(row) })
        }
    }
}

@Composable
fun GroupsPage(
    all: List<Item>,
    keyOf: (Item) -> String,
    titleOf: (Item) -> String,
    icon: ImageVector,
    unit: String,
    open: String?,
    onOpen: (String?) -> Unit,
    play: (List<Item>, Item) -> Unit,
    onMore: (Item) -> Unit
) {
    val groups = remember(all) {
        all.groupBy(keyOf).toList().sortedBy { titleOf(it.second.first()).lowercase() }
    }
    if (all.isEmpty()) {
        EmptyState("אין כאן כלום עדיין", "הוסיפו קבצים למכשיר והם יופיעו כאן")
        return
    }
    if (open == null) {
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 120.dp)) {
            item(key = "hint") {
                Text(
                    "לחיצה כפולה פותחת", color = Dim, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            items(groups, key = { it.first }) { (k, list) ->
                GroupCard(
                    icon, titleOf(list.first()), "${list.size} $unit",
                    Modifier.combinedClickable(onClick = {}, onDoubleClick = { onOpen(k) })
                ) { Icon(Icons.Outlined.ChevronLeft, null, tint = Dim) }
            }
        }
    } else {
        val list = groups.firstOrNull { it.first == open }?.second ?: emptyList()
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Outlined.ArrowBack, null, tint = TextC) }
                Text(
                    list.firstOrNull()?.let { titleOf(it) } ?: "", color = TextC, fontWeight = FontWeight.SemiBold,
                    fontSize = 19.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (list.isNotEmpty() && !list.first().isVideo) {
                Row(Modifier.padding(start = 18.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("נגן הכל", Icons.Filled.PlayArrow, true) { play(list, list.first()) }
                    PillButton("ערבב", Icons.Outlined.Shuffle, false) { Pb.play(list.shuffled(), 0) }
                }
            }
            ItemsPage(listOf("" to list), "הקבוצה ריקה", "", play, onMore)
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
            PillButton("פלייליסט חדש", Icons.Outlined.Add, true, Modifier.padding(start = 18.dp, top = 12.dp)) { showNew = true }
            if (Store.playlists.isEmpty()) {
                EmptyState("אין פלייליסטים", "צרו פלייליסט והוסיפו אליו שירים דרך התפריט ⋮")
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 120.dp)) {
                    items(Store.playlists.keys.sorted(), key = { it }) { name ->
                        val count = Store.playlists[name]?.size ?: 0
                        GroupCard(Icons.Outlined.QueueMusic, name, "$count פריטים", Modifier.clickable { onOpen(name) }) {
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
                Text(open, color = TextC, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (list.isNotEmpty()) {
                Row(Modifier.padding(start = 18.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("נגן הכל", Icons.Filled.PlayArrow, true) { play(list, list.first()) }
                    PillButton("ערבב", Icons.Outlined.Shuffle, false) { Pb.play(list.filter { !it.isVideo }.shuffled(), 0) }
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
fun SearchScreen(onClose: () -> Unit, play: (List<Item>, Item) -> Unit, onMore: (Item) -> Unit) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val results = remember(q, Library.items) {
        val s = q.trim().lowercase()
        if (s.isEmpty()) emptyList() else Library.items.filter {
            it.title.lowercase().contains(s) || it.artist.lowercase().contains(s) ||
                it.folder.lowercase().contains(s) || it.album.lowercase().contains(s)
        }.take(200)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(Th.current.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.ArrowBack, null, tint = TextC) }
            TextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                placeholder = { Text("חיפוש שירים, אמנים, תיקיות") },
                modifier = Modifier.weight(1f).focusRequester(focus),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                )
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        ItemsPage(
            listOf("" to results),
            if (q.isBlank()) "חיפוש" else "לא נמצאו תוצאות",
            if (q.isBlank()) "הקלידו כדי לחפש בכל הספרייה" else "נסו מילה אחרת",
            play, onMore
        )
    }
}

@Composable
fun QueueScreen(onClose: () -> Unit) {
    val c = Pb.controller
    val version = Pb.queueVersion
    val keys = remember(version, c, Pb.currentKey) {
        if (c == null) emptyList() else List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId }
    }
    Column(Modifier.fillMaxSize().background(Th.current.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.ArrowBack, null, tint = TextC) }
            Text("תור ניגון", color = TextC, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${keys.size}", color = Dim, modifier = Modifier.padding(end = 16.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        if (keys.isEmpty()) {
            EmptyState("התור ריק", "בחרו שיר להשמעה, או הוסיפו שירים דרך התפריט ⋮")
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(keys) { i, k ->
                    val it0 = Library.byKey[k]
                    if (it0 != null) {
                        val playing = Pb.currentKey == k && c?.currentMediaItemIndex == i
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (playing) Accent.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { c?.seekTo(i, 0L); c?.play() }.padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${i + 1}", color = Dim, fontSize = 12.sp, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
                            Thumb(it0, Modifier.size(44.dp), corner = 10.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it0.title, color = if (playing) Accent else TextC, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(it0.artist.ifBlank { it0.folder }, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { c?.removeMediaItem(i) }) {
                                Icon(Icons.Outlined.Close, null, tint = Dim, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniPlayer(item: Item, onOpen: () -> Unit, onQueue: () -> Unit) {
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
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()
            .shadow(10.dp, shape).clip(shape).background(Surface2C).clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(item, Modifier.size(46.dp), corner = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = TextC, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(item.artist.ifBlank { item.folder }, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onQueue) { Icon(Icons.Outlined.QueueMusic, null, tint = Dim, modifier = Modifier.size(22.dp)) }
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable { Pb.toggle() },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (Pb.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = OnAccent, modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = { Pb.controller?.seekToNextMediaItem() }) {
                Icon(Icons.Filled.SkipNext, null, tint = TextC, modifier = Modifier.size(26.dp))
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
private fun ActionChip(icon: ImageVector, text: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) Color(0x40FFFFFF) else Color(0x1FFFFFFF))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
fun FullPlayer(
    item: Item,
    onClose: () -> Unit,
    onAdd: (Item) -> Unit,
    onQueue: () -> Unit,
    onSleep: () -> Unit
) {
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
            drawRect(Brush.verticalGradient(listOf(base, lerp(base, Color.Black, 0.55f))))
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
            Spacer(Modifier.height(8.dp))

            // art: tap = play/pause, double tap = like, long press = change image, swipe = next/previous
            Thumb(
                item,
                Modifier.fillMaxWidth().aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(28.dp))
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
            Spacer(Modifier.height(22.dp))
            Text(item.title, color = white, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text(item.artist.ifBlank { item.folder }, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))

            SeekBar(item.key, sliderColors)
            Spacer(Modifier.height(4.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c?.shuffleModeEnabled = !Pb.shuffle }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Shuffle, null, tint = if (Pb.shuffle) white else faint, modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = { c?.seekToPreviousMediaItem() }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.SkipPrevious, null, tint = white, modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = { c?.seekTo(((c.currentPosition) - 10_000).coerceAtLeast(0)) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Replay10, null, tint = white, modifier = Modifier.size(26.dp))
                }
                Box(
                    Modifier.size(68.dp).clip(CircleShape).background(white).clickable { Pb.toggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (Pb.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color(0xFF111111), modifier = Modifier.size(38.dp))
                }
                IconButton(onClick = { c?.seekTo(((c.currentPosition) + 10_000).coerceAtMost(maxOf(0L, c.duration))) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Forward10, null, tint = white, modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = { c?.seekToNextMediaItem() }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.SkipNext, null, tint = white, modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = {
                    c?.repeatMode = when (Pb.repeat) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        if (Pb.repeat == Player.REPEAT_MODE_ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat, null,
                        tint = if (Pb.repeat != Player.REPEAT_MODE_OFF) white else faint, modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                ActionChip(Icons.Outlined.QueueMusic, "תור", false, onQueue)
                ActionChip(Icons.Outlined.Bedtime, if (Pb.sleepEnd > 0L) "טיימר פעיל" else "טיימר", Pb.sleepEnd > 0L, onSleep)
                ActionChip(Icons.Outlined.Speed, fmtSpeed(Pb.speed), Pb.speed != 1f) {
                    val i = SPEEDS.indexOfFirst { kotlin.math.abs(it - Pb.speed) < 0.01f }
                    c?.setPlaybackSpeed(SPEEDS[(i + 1) % SPEEDS.size])
                }
                ActionChip(Icons.Outlined.Equalizer, "אקוולייזר", showEq) { showEq = !showEq }
                ActionChip(Icons.Outlined.PlaylistAdd, "פלייליסט", false) { onAdd(item) }
                ActionChip(Icons.Outlined.Edit, "עריכה", false) { Actions.edit(item) }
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
