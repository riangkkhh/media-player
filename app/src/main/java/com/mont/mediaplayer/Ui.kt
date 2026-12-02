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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

/** Small bounded pool for artwork loading (keeps scrolling smooth). */
object Bg {
    val dispatcher = Executors.newFixedThreadPool(3).asCoroutineDispatcher()
}

@Composable
fun MediaTheme(content: @Composable () -> Unit) {
    val t = Th.current
    val scheme = if (t.dark) darkColorScheme(
        primary = t.accent, onPrimary = OnAccent, secondary = t.accent,
        background = t.bg, onBackground = t.text,
        surface = t.surface, onSurface = t.text,
        surfaceContainer = t.surface2, surfaceContainerHigh = t.surface2,
        outline = t.line, outlineVariant = t.line
    ) else lightColorScheme(
        primary = t.accent, onPrimary = OnAccent, secondary = t.accent,
        background = t.bg, onBackground = t.text,
        surface = t.surface, onSurface = t.text,
        surfaceContainer = t.surface2, surfaceContainerHigh = t.surface2,
        outline = t.line, outlineVariant = t.line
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
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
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
fun Thumb(item: Item, modifier: Modifier, px: Int = 160, corner: Dp = 12.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, item.key, px, Covers.version) {
        value = withContext(Bg.dispatcher) { Art.load(ctx, item, px) }
    }
    Box(modifier.clip(RoundedCornerShape(corner)).background(Surface2C), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(
                if (item.isVideo) Icons.Outlined.Movie else Icons.Outlined.MusicNote, null,
                tint = Dim, modifier = Modifier.fillMaxSize(0.45f)
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, count: Int? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = TextC, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (count != null) {
            Spacer(Modifier.width(8.dp))
            Text("$count", color = Dim, fontSize = 13.sp)
        }
    }
}

@Composable
fun PillButton(text: String, icon: ImageVector, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (filled) Accent else Surface2C
    val fg = if (filled) OnAccent else TextC
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun GroupCard(
    icon: ImageVector,
    title: String,
    sub: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
            .background(Surface2C).then(modifier).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Accent, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextC, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Dim, fontSize = 12.sp)
        }
        trailing()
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
    val isFav = Store.favSet.contains(item.key)
    val playing = Pb.currentKey == item.key
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
            .background(if (playing) Accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Thumb(
            item,
            Modifier.size(50.dp).combinedClickable(onClick = onClick, onLongClick = { Actions.cover(item) }),
            corner = 12.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (playing) Accent else TextC, fontWeight = FontWeight.Medium, fontSize = 15.sp
            )
            Text(
                listOfNotNull(item.artist.ifBlank { null }, fmt(item.durationMs)).joinToString("  ·  "),
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = Dim, fontSize = 12.sp
            )
        }
        if (badge != null) Text(badge, color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (isFav) Icon(Icons.Filled.Favorite, null, tint = Pink, modifier = Modifier.size(16.dp))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, null, tint = Dim, modifier = Modifier.size(22.dp)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (!item.isVideo) {
                    DropdownMenuItem(
                        text = { Text("נגן הבא") },
                        leadingIcon = { Icon(Icons.Outlined.SkipNext, null) },
                        onClick = { menu = false; Pb.playNext(item) }
                    )
                    DropdownMenuItem(
                        text = { Text("הוסף לתור") },
                        leadingIcon = { Icon(Icons.Outlined.QueueMusic, null) },
                        onClick = { menu = false; Pb.addToQueue(item) }
                    )
                }
                DropdownMenuItem(
                    text = { Text("הוסף לפלייליסט") },
                    leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                    onClick = { menu = false; onMore() }
                )
                DropdownMenuItem(
                    text = { Text(if (isFav) "הסר ממועדפים" else "הוסף למועדפים") },
                    leadingIcon = { Icon(if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, null) },
                    onClick = { menu = false; Store.toggleFav(item.key) }
                )
                DropdownMenuItem(
                    text = { Text("ערוך שם / תיקייה") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                    onClick = { menu = false; Actions.edit(item) }
                )
                DropdownMenuItem(
                    text = { Text("החלף תמונה") },
                    leadingIcon = { Icon(Icons.Outlined.Image, null) },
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
        title = { Text("ערכת נושא") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Th.all.forEachIndexed { i, t ->
                    val selected = i == Th.index
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape)
                            .border(if (selected) 1.5.dp else 1.dp, if (selected) Accent else Line, shape)
                            .clickable { Store.saveTheme(i) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(t.bg)
                                .border(1.dp, t.line, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(50)).background(t.accent))
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(t.name, Modifier.weight(1f), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        if (selected) Icon(Icons.Outlined.Check, null, tint = Accent)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } }
    )
}

@Composable
fun SleepDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("טיימר שינה") },
        text = {
            Column {
                if (Pb.sleepEnd > 0L) {
                    Text(
                        "המוזיקה תיעצר בשעה " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(Pb.sleepEnd)),
                        color = Accent, modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    TextButton(
                        onClick = { Pb.setSleep(m); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("$m דקות") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } },
        dismissButton = {
            if (Pb.sleepEnd > 0L) TextButton(onClick = { Pb.setSleep(0); onDismiss() }) { Text("בטל טיימר") }
        }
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
