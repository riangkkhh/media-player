package com.mont.mediaplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

data class AppTheme(
    val name: String,
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val accent: Color,
    val text: Color,
    val dim: Color
)

object Th {
    val all = listOf(
        AppTheme("לילה", true, Color(0xFF0A0B10), Color(0xFF12141B), Color(0xFF1A1D27), Color(0x1FFFFFFF), Color(0xFF5B9DFF), Color(0xFFF3F5FA), Color(0x99F3F5FA)),
        AppTheme("אמולד", true, Color(0xFF000000), Color(0xFF0C0C0C), Color(0xFF161616), Color(0x1FFFFFFF), Color(0xFFFF5A6E), Color(0xFFFFFFFF), Color(0x99FFFFFF)),
        AppTheme("בהיר", false, Color(0xFFF3F4F8), Color(0xFFFFFFFF), Color(0xFFE9EBF2), Color(0x1F000000), Color(0xFF3D5AFE), Color(0xFF12141A), Color(0x9912141A)),
        AppTheme("ירוק", true, Color(0xFF08100C), Color(0xFF0F1A14), Color(0xFF16241C), Color(0x1FFFFFFF), Color(0xFF2ED47A), Color(0xFFEEF8F2), Color(0x99EEF8F2)),
        AppTheme("סגול", true, Color(0xFF0C0A14), Color(0xFF14111F), Color(0xFF1D1830), Color(0x1FFFFFFF), Color(0xFFA78BFA), Color(0xFFF2EFFB), Color(0x99F2EFFB)),
        AppTheme("ענבר", true, Color(0xFF0F0C07), Color(0xFF18130B), Color(0xFF211A0F), Color(0x1FFFFFFF), Color(0xFFFFB020), Color(0xFFFAF4E8), Color(0x99FAF4E8)),
        AppTheme("חול", false, Color(0xFFF6F1E9), Color(0xFFFFFCF7), Color(0xFFEDE5D8), Color(0x1F000000), Color(0xFFC4572B), Color(0xFF1F1A14), Color(0x991F1A14))
    )
    var index by mutableIntStateOf(0)
    val current: AppTheme get() = all[index.coerceIn(0, all.lastIndex)]
}

val Accent: Color get() = Th.current.accent
val Dim: Color get() = Th.current.dim
val TextC: Color get() = Th.current.text
val Line: Color get() = Th.current.line
val SurfaceC: Color get() = Th.current.surface
val Surface2C: Color get() = Th.current.surface2
val OnAccent: Color get() = if (Th.current.accent.luminance() > 0.45f) Color(0xFF0B0B0F) else Color.White
val Pink = Color(0xFFFF5470)
