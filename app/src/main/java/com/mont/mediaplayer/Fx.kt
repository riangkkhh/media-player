package com.mont.mediaplayer

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Flat, calm background that follows the theme (no continuous animation = faster). */
@Composable
fun AppBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Th.current.bg), content = content)
}

fun dominant(bmp: Bitmap?): Color {
    if (bmp == null) return Color(0xFF2A2750)
    return try {
        Color(Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0))
    } catch (_: Exception) {
        Color(0xFF2A2750)
    }
}
