package com.mont.mediaplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

data class AppTheme(
    val name: String,
    val dark: Boolean,
    val bg1: Color, val bg2: Color, val bg3: Color,
    val glowA: Color, val glowB: Color,
    val accent: Color, val text: Color, val dim: Color,
    val glass: Color, val card: Color
)

object Th {
    val all = listOf(
        AppTheme("סגול כהה", true, Color(0xFF0F0C29), Color(0xFF302B63), Color(0xFF24243E), Color(0x55B388FF), Color(0x44FF4081), Color(0xFFB388FF), Color.White, Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0xF0201C45)),
        AppTheme("לבן", false, Color(0xFFF8F6FF), Color(0xFFECE6FF), Color(0xFFF3F0FA), Color(0x33B388FF), Color(0x22FF80AB), Color(0xFF6200EA), Color(0xFF1A1630), Color(0x99000000), Color(0x14000000), Color(0xF5FFFFFF)),
        AppTheme("שחור מלא", true, Color(0xFF000000), Color(0xFF0A0A0A), Color(0xFF000000), Color(0x22FFFFFF), Color(0x11FFFFFF), Color(0xFF00E5FF), Color.White, Color(0x99FFFFFF), Color(0x1AFFFFFF), Color(0xF0151515)),
        AppTheme("אוקיינוס", true, Color(0xFF021B33), Color(0xFF065A82), Color(0xFF021B33), Color(0x5540C4FF), Color(0x4400E5C3), Color(0xFF4FC3F7), Color.White, Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0xF00A2A44)),
        AppTheme("שקיעה", true, Color(0xFF2D0B3A), Color(0xFF8E2D55), Color(0xFF3A1030), Color(0x55FFB74D), Color(0x44FF5252), Color(0xFFFFB74D), Color.White, Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0xF03A1030)),
        AppTheme("יער", true, Color(0xFF051F14), Color(0xFF14532D), Color(0xFF06261A), Color(0x5569F0AE), Color(0x44B2FF59), Color(0xFF69F0AE), Color.White, Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0xF00A3320)),
        AppTheme("ורוד בהיר", false, Color(0xFFFFF0F5), Color(0xFFFFD6E8), Color(0xFFFFF5F8), Color(0x44FF4081), Color(0x33B388FF), Color(0xFFD81B60), Color(0xFF3B1226), Color(0x99000000), Color(0x14000000), Color(0xF5FFFFFF))
    )
    var index by mutableIntStateOf(0)
    val current: AppTheme get() = all[index.coerceIn(0, all.lastIndex)]
}

val Accent: Color get() = Th.current.accent
val Dim: Color get() = Th.current.dim
val TextC: Color get() = Th.current.text
val Glass: Color get() = Th.current.glass
val CardC: Color get() = Th.current.card
val Pink = Color(0xFFFF4081)
