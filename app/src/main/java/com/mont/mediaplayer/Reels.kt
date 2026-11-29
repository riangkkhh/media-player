package com.mont.mediaplayer

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val REEL_SPEEDS = listOf(0.5f, 1f, 1.5f, 2f)

/** TikTok-style vertical feed of videos: swipe up/down, tap = pause, double tap = like. */
@Composable
fun ReelsScreen(
    list: List<Item>,
    start: Int,
    onClose: () -> Unit,
    onClassic: (Int) -> Unit,
    onAdd: (Item) -> Unit
) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = start) { list.size }
    var muted by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }
    var showThumb by remember { mutableStateOf(true) }
    var frac by remember { mutableFloatStateOf(0f) }

    val exo = remember {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItems(
                list.map { MediaItem.Builder().setMediaId(it.key).setUri(it.uri).build() },
                start, 0L
            )
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        Pb.controller?.pause()
        val l = object : Player.Listener {
            override fun onRenderedFirstFrame() { showThumb = false }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l); exo.release() }
    }
    LaunchedEffect(pager.settledPage) {
        val p = pager.settledPage
        showThumb = true
        if (exo.currentMediaItemIndex != p) exo.seekTo(p, 0L)
        paused = false
        exo.playWhenReady = true
        Store.markPlayed(list[p].key)
        delay(800)
        showThumb = false
    }
    LaunchedEffect(muted) { exo.volume = if (muted) 0f else 1f }
    LaunchedEffect(speed) { exo.setPlaybackSpeed(speed) }
    LaunchedEffect(Unit) {
        while (true) {
            val d = exo.duration
            frac = if (d > 0) (exo.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
            delay(200)
        }
    }
    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(pager, Modifier.fillMaxSize()) { page ->
            ReelPage(
                item = list[page],
                current = pager.settledPage == page,
                exo = exo,
                showThumb = showThumb,
                paused = paused,
                muted = muted,
                speed = speed,
                progress = { frac },
                onTogglePause = { paused = !paused; exo.playWhenReady = !paused },
                onMute = { muted = !muted },
                onSpeed = {
                    val i = REEL_SPEEDS.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }
                    speed = REEL_SPEEDS[(i + 1) % REEL_SPEEDS.size]
                },
                onAdd = { onAdd(list[page]) },
                onSeek = { f ->
                    val d = exo.duration
                    if (d > 0) exo.seekTo((f * d).toLong())
                }
            )
        }
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Icons.Outlined.ArrowBack, onClose)
            Spacer(Modifier.weight(1f))
            Text(
                "${pager.currentPage + 1}/${list.size}", color = Color.White, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x66000000)).padding(horizontal = 10.dp, vertical = 5.dp)
            )
            Spacer(Modifier.width(8.dp))
            RoundBtn(Icons.Outlined.Fullscreen) { onClassic(pager.currentPage) }
        }
    }
}

@Composable
private fun RoundBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(Color(0x66000000)).clickable(onClick = onClick),
        Alignment.Center
    ) { Icon(icon, null, tint = Color.White) }
}

@Composable
private fun ReelAction(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0x55000000)), Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(28.dp))
        }
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun ReelPage(
    item: Item,
    current: Boolean,
    exo: ExoPlayer,
    showThumb: Boolean,
    paused: Boolean,
    muted: Boolean,
    speed: Float,
    progress: () -> Float,
    onTogglePause: () -> Unit,
    onMute: () -> Unit,
    onSpeed: () -> Unit,
    onAdd: () -> Unit,
    onSeek: (Float) -> Unit
) {
    var heart by remember { mutableStateOf(false) }
    LaunchedEffect(heart) { if (heart) { delay(650); heart = false } }
    val isFav = Store.favorites.contains(item.key)

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(item.key) {
            detectTapGestures(
                onTap = { onTogglePause() },
                onDoubleTap = {
                    if (!Store.favorites.contains(item.key)) Store.toggleFav(item.key)
                    heart = true
                }
            )
        }
    ) {
        if (current) {
            AndroidView(
                factory = { c ->
                    PlayerView(c).apply {
                        player = exo
                        useController = false
                        keepScreenOn = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        AnimatedVisibility(visible = !current || showThumb, exit = fadeOut()) { FullThumb(item) }

        // bottom info
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .navigationBarsPadding().padding(start = 16.dp, end = 84.dp, top = 56.dp, bottom = 34.dp)
        ) {
            Text(item.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text("${item.folder}  •  ${fmt(item.durationMs)}", color = Color(0xCCFFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // right actions
        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ReelAction(if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, "אהבתי", if (isFav) Color(0xFFFF4081) else Color.White) { Store.toggleFav(item.key) }
            ReelAction(Icons.Outlined.PlaylistAdd, "פלייליסט", onClick = onAdd)
            ReelAction(Icons.Outlined.Speed, fmtSpeed(speed), onClick = onSpeed)
            ReelAction(if (muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp, "קול", onClick = onMute)
        }

        // seek bar
        if (current) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().height(26.dp)
                    .pointerInput(Unit) { detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) } }
                    .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> onSeek((ch.position.x / size.width).coerceIn(0f, 1f)) } },
                contentAlignment = Alignment.BottomCenter
            ) {
                LinearProgressIndicator(
                    progress = { progress() },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = Accent, trackColor = Color(0x44FFFFFF)
                )
            }
        }

        AnimatedVisibility(
            visible = paused && current, modifier = Modifier.align(Alignment.Center),
            enter = scaleIn(initialScale = 0.5f) + fadeIn(), exit = fadeOut()
        ) { Icon(Icons.Outlined.PlayArrow, null, tint = Color(0xDDFFFFFF), modifier = Modifier.size(96.dp)) }

        AnimatedVisibility(
            visible = heart, modifier = Modifier.align(Alignment.Center),
            enter = scaleIn(initialScale = 0.3f) + fadeIn(), exit = fadeOut()
        ) { Icon(Icons.Filled.Favorite, null, tint = Color(0xFFFF4081), modifier = Modifier.size(120.dp)) }
    }
}

@Composable
fun FullThumb(item: Item) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, item.key) {
        value = withContext(Dispatchers.IO) { Art.load(ctx, item, 720) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}
