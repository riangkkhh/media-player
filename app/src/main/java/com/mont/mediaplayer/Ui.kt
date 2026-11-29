package com.mont.mediaplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MediaTheme(content: @Composable () -> Unit) {
    val t = Th.current
    val scheme = if (t.dark) darkColorScheme(
        primary = t.accent, onPrimary = Color.Black, secondary = t.accent,
        background = t.bg1, surface = lerp(t.bg2, Color.Black, 0.45f),
        onBackground = t.text, onSurface = t.text
    ) else lightColorScheme(
        primary = t.accent, onPrimary = Color.White, secondary = t.accent,
        background = t.bg1, surface = Color.White,
        onBackground = t.text, onSurface = t.text
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

fun fmt(ms: Long): String {
    if (ms < 0) return "0:00"
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun fmtSpeed(s: Float): String = (if (s % 1f == 0f) s.toInt().toString() else s.toString()) + "x"

object Art {
    private val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun invalidate(key: String) {
        for (k in cache.snapshot().keys) if (k.startsWith("$key@")) cache.remove(k)
    }

    private fun decode(path: String, px: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= px && o.outHeight / (s * 2) >= px) s *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    fun load(ctx: Context, item: Item, px: Int): Bitmap? {
        val k = "${item.key}@$px"
        cache.get(k)?.let { return it }
        var bmp: Bitmap? = null
        val custom = Covers.file(item.key)
        if (custom != null) {
            try { bmp = decode(custom.path, px) } catch (_: Exception) {}
        }
        if (bmp == null && Build.VERSION.SDK_INT >= 29) {
            try { bmp = ctx.contentResolver.loadThumbnail(item.uri, Size(px, px), null) } catch (_: Exception) {}
        }
        if (bmp == null && !item.isVideo) {
            try {
                val r = MediaMetadataRetriever()
                r.setDataSource(ctx, item.uri)
                val b = r.embeddedPicture
                r.release()
                if (b != null) bmp = BitmapFactory.decodeByteArray(b, 0, b.size)
            } catch (_: Exception) {}
        }
        if (bmp != null) cache.put(k, bmp)
        return bmp
    }
}

@Composable
fun Thumb(item: Item, modifier: Modifier, px: Int = 200, corner: Dp = 12.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, item.key, px, Covers.version) {
        value = withContext(Dispatchers.IO) { Art.load(ctx, item, px) }
    }
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(Glass),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(
                if (item.isVideo) Icons.Default.Movie else Icons.Default.MusicNote, null,
                tint = Dim, modifier = Modifier.fillMaxSize(0.5f)
            )
        }
    }
}

@Composable
fun ItemRow(
    item: Item,
    badge: String?,
    onClick: () -> Unit,
    onMore: () -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    val isFav = Store.favorites.contains(item.key)
    val playing = Pb.currentKey == item.key
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Thumb(
            item,
            Modifier.size(52.dp).combinedClickable(onClick = onClick, onLongClick = { Actions.cover(item) })
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (playing) Accent else TextC, fontWeight = FontWeight.SemiBold
            )
            Text(
                listOfNotNull(item.artist.ifBlank { null }, fmt(item.durationMs)).joinToString(" • "),
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = Dim, fontSize = 12.sp
            )
        }
        if (badge != null) Text(badge, color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
        IconButton(onClick = { Store.toggleFav(item.key) }) {
            Icon(
                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null,
                tint = if (isFav) Pink else Dim
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, null, tint = Dim) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("הוסף לפלייליסט") },
                    leadingIcon = { Icon(Icons.Default.PlaylistAdd, null) },
                    onClick = { menu = false; onMore() }
                )
                DropdownMenuItem(
                    text = { Text("ערוך שם / תיקייה") },
                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                    onClick = { menu = false; Actions.edit(item) }
                )
                DropdownMenuItem(
                    text = { Text("החלף תמונה") },
                    leadingIcon = { Icon(Icons.Default.Image, null) },
                    onClick = { menu = false; Actions.cover(item) }
                )
            }
        }
        extra?.invoke()
    }
}

@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("פלייליסט חדש") },
        text = {
            OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("שם הפלייליסט") })
        },
        confirmButton = {
            TextButton(onClick = {
                if (Store.createPlaylist(name)) { onCreated(name.trim()) }
            }) { Text("צור") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } }
    )
}

@Composable
fun AddToPlaylistDialog(item: Item, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("הוספה לפלייליסט") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Store.playlists.keys.sorted().forEach { pl ->
                    TextButton(
                        onClick = { Store.addToPlaylist(pl, item.key); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(pl) }
                }
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("פלייליסט חדש") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim()
                if (n.isNotEmpty()) {
                    Store.createPlaylist(n)
                    Store.addToPlaylist(n, item.key)
                    onDismiss()
                }
            }) { Text("צור והוסף") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("סגור") } }
    )
}

@Composable
fun ThemeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ערכות נושא") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Th.all.forEachIndexed { i, t ->
                    val selected = i == Th.index
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable { Store.saveTheme(i) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(t.bg1, t.bg2, t.accent)))
                                .border(2.dp, if (selected) t.accent else Color.Gray, CircleShape)
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(t.name, Modifier.weight(1f), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                        if (selected) Icon(Icons.Default.Check, null, tint = t.accent)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } }
    )
}

@Composable
fun EditItemDialog(item: Item, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(item.title) }
    var folder by remember { mutableStateOf(item.folder) }
    val folders = remember(Library.items) {
        Library.items.filter { it.isVideo == item.isVideo }.map { it.folder }.distinct().sorted()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("עריכה") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text("שם") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(folder, { folder = it }, label = { Text("תיקייה (חדשה או קיימת)") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("תיקיות קיימות:", fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    folders.forEach { f ->
                        FilterChip(selected = f == folder, onClick = { folder = f }, label = { Text(f, maxLines = 1) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("השינויים נשמרים בתוך האפליקציה בלבד ולא משנים את הקבצים עצמם.", fontSize = 11.sp, color = Dim)
            }
        },
        confirmButton = {
            TextButton(onClick = { Store.setOverrides(item.key, title.trim(), folder.trim()); onDismiss() }) { Text("שמור") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { Store.clearOverrides(item.key); onDismiss() }) { Text("אפס") }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        }
    )
}
