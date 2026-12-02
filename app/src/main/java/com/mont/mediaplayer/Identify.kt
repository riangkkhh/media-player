package com.mont.mediaplayer

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun IdentifyScreen(onClose: () -> Unit, onPlay: (Item) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableIntStateOf(0) }      // 0 = hum, 1 = listen
    var phase by remember { mutableIntStateOf(0) }     // 0 idle, 1 recording, 2 analyzing, 3 result
    var level by remember { mutableFloatStateOf(0f) }
    var stop by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf<List<Hit>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    var wantStart by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    LaunchedEffect(Unit) {
        if (!Recog.running && Library.items.any { !it.isVideo }) Recog.startIndexing(ctx)
    }

    val begin: () -> Unit = {
        hits = emptyList()
        note = ""
        stop = false
        elapsed = 0
        phase = 1
        Pb.controller?.pause()
        scope.launch {
            val maxSec = if (mode == 0) 12 else 10
            val t0 = System.currentTimeMillis()
            val ticker = launch {
                while (true) {
                    elapsed = ((System.currentTimeMillis() - t0) / 1000).toInt()
                    delay(250)
                }
            }
            val audio = Recog.record(maxSec, { level = it }, { stop })
            ticker.cancel()
            if (audio == null) {
                phase = 0
                note = "לא ניתן להקליט. בדקו את הרשאת המיקרופון"
                return@launch
            }
            phase = 2
            val out = if (mode == 0) Recog.matchHum(ctx, audio) else Recog.matchListen(ctx, audio)
            hits = out.hits
            note = out.message
            phase = 3
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) wantStart = true else note = "נדרשת הרשאת מיקרופון כדי לזהות שירים"
    }
    LaunchedEffect(wantStart) {
        if (wantStart) {
            wantStart = false
            begin()
        }
    }

    val ready = Recog.done > 0
    val indexing = Recog.running

    Column(
        Modifier.fillMaxSize().background(Th.current.bg).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.ArrowBack, null, tint = TextC) }
            Text("זיהוי שיר", color = TextC, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))

        // index status
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface2C).padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.GraphicEq, null, tint = Accent)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (indexing) "מכין את הספרייה לזיהוי… ${Recog.done}/${Recog.total}"
                    else if (ready) "הספרייה מוכנה לזיהוי: ${Recog.done} שירים"
                    else "הספרייה עדיין לא הוכנה לזיהוי",
                    color = TextC, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f)
                )
            }
            if (indexing && Recog.total > 0) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { Recog.done.toFloat() / Recog.total },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Accent, trackColor = Line
                )
                Text(
                    "ההכנה נעשית פעם אחת ברקע. אפשר להמשיך להשתמש באפליקציה, ושירים חדשים יצטרפו אוטומטית.",
                    color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                )
            } else if (!indexing && Recog.done < Recog.total) {
                TextButton(onClick = { Recog.startIndexing(ctx) }) { Text("המשך הכנה") }
            }
        }
        Spacer(Modifier.height(18.dp))

        // mode switch
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Surface2C).padding(4.dp)
        ) {
            listOf("זמזום" to 0, "שיר מנגן" to 1).forEach { (label, m) ->
                val sel = mode == m
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (sel) Accent else Color.Transparent)
                        .clickable(enabled = phase != 1 && phase != 2) { mode = m; phase = 0; hits = emptyList(); note = "" }
                        .padding(horizontal = 26.dp, vertical = 9.dp)
                ) {
                    Text(label, color = if (sel) OnAccent else Dim, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (mode == 0) "זמזמו או שירו את המנגינה של שיר מהספרייה (5–12 שניות)"
            else "קרבו את הטלפון לרמקול שמנגן שיר מהספרייה (10 שניות)",
            color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center
        )
        if (mode == 0) {
            Text(
                "זיהוי בזמזום הוא ניסיוני ועובד הכי טוב עם שירים שהשירה בהם בולטת",
                color = Dim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(Modifier.height(26.dp))

        // mic button with ripples
        val pulse by animateFloatAsState(if (phase == 1) (1f + (level * 4f).coerceAtMost(0.25f)) else 1f, tween(120), label = "pulse")
        Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
            if (phase == 1) {
                val inf = rememberInfiniteTransition(label = "rip")
                val a by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Restart), label = "a")
                val b = (a + 0.5f) % 1f
                listOf(a, b).forEach { s ->
                    Box(
                        Modifier.size(120.dp)
                            .graphicsLayer { scaleX = 1f + s * 0.75f; scaleY = 1f + s * 0.75f; alpha = (1f - s) * 0.7f }
                            .border(2.dp, Accent, CircleShape)
                    )
                }
            }
            Box(
                Modifier.size(120.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse }
                    .clip(CircleShape).background(if (phase == 2) Surface2C else Accent)
                    .clickable(enabled = phase != 2) {
                        if (phase == 1) {
                            stop = true
                        } else {
                            val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) begin() else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (phase == 1) Icons.Outlined.Stop else Icons.Outlined.Mic, null,
                    tint = if (phase == 2) Dim else OnAccent, modifier = Modifier.size(52.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            when (phase) {
                1 -> "מקשיב… " + fmt(elapsed * 1000L) + "  ·  לחצו לסיום"
                2 -> "מנתח…"
                3 -> if (hits.isEmpty()) "לא נמצאה התאמה" else "נמצאו תוצאות"
                else -> "לחצו כדי להתחיל"
            },
            color = TextC, fontWeight = FontWeight.Medium, fontSize = 15.sp
        )
        if (note.isNotEmpty()) {
            Text(note, color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(18.dp))

        hits.forEach { h ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (h.strong) Accent.copy(alpha = 0.16f) else Surface2C)
                    .clickable { onPlay(h.item) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Thumb(h.item, Modifier.size(52.dp), corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(h.item.title, color = TextC, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(h.item.artist.ifBlank { h.item.folder }, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(h.label, color = if (h.strong) Accent else Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}
