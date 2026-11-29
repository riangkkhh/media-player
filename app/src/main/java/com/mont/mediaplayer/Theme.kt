package com.mont.mediaplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

data class AppTheme(
    val name: String,
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val line: Color,
    val accent: Color,
    val text: Color,
    val dim: Color
)

object Th {
    val all = listOf(
        AppTheme("גרפיט", true, Color(0xFF0F1115), Color(0xFF161920), Color(0x2EFFFFFF), Color(0xFF7AA2FF), Color(0xFFF2F4F8), Color(0x99F2F4F8)),
        AppTheme("לבן", false, Color(0xFFFAFAFC), Color(0xFFFFFFFF), Color(0x26000000), Color(0xFF2F54EB), Color(0xFF111318), Color(0x99111318)),
        AppTheme("שחור מלא", true, Color(0xFF000000), Color(0xFF0B0B0B), Color(0x33FFFFFF), Color(0xFFEDEDED), Color(0xFFFFFFFF), Color(0x99FFFFFF)),
        AppTheme("סגול", true, Color(0xFF0E0B16), Color(0xFF161224), Color(0x2EFFFFFF), Color(0xFFB59CFF), Color(0xFFF3F0FA), Color(0x99F3F0FA)),
        AppTheme("ירוק", true, Color(0xFF0A0F0D), Color(0xFF111A16), Color(0x2EFFFFFF), Color(0xFF5FD3A0), Color(0xFFEFF7F3), Color(0x99EFF7F3)),
        AppTheme("חול", false, Color(0xFFF5F1EA), Color(0xFFFBF9F5), Color(0x29000000), Color(0xFFB4532A), Color(0xFF1F1A14), Color(0x991F1A14))
    )
    var index by mutableIntStateOf(0)
    val current: AppTheme get() = all[index.coerceIn(0, all.lastIndex)]
}

val Accent: Color get() = Th.current.accent
val Dim: Color get() = Th.current.dim
val TextC: Color get() = Th.current.text
val Line: Color get() = Th.current.line
val SurfaceC: Color get() = Th.current.surface
val Pink = Color(0xFFFF5470)
