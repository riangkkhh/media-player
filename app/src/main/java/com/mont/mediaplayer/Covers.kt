package com.mont.mediaplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Actions that screens can trigger from anywhere (set by Main). */
object Actions {
    var cover: (Item) -> Unit = {}
    var edit: (Item) -> Unit = {}
}

/** Custom cover images chosen by the user (stored privately in the app). */
object Covers {
    var dir: File? = null
    var version by mutableIntStateOf(0)

    fun init(ctx: Context) {
        dir = File(ctx.filesDir, "covers").apply { mkdirs() }
    }

    fun file(key: String): File? {
        val d = dir ?: return null
        val f = File(d, "$key.jpg")
        return if (f.exists()) f else null
    }

    fun has(key: String): Boolean = file(key) != null

    /** Run on a background thread. */
    fun save(ctx: Context, key: String, uri: Uri) {
        try {
            val d = dir ?: return
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / sample > 1400 || opts.outHeight / sample > 1400) sample *= 2
            val bmp = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return
            File(d, "$key.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (_: Exception) {}
    }

    fun reset(key: String) {
        file(key)?.delete()
        bump(key)
    }

    /** Call on the main thread after the file changed. */
    fun bump(key: String) {
        Art.invalidate(key)
        version++
    }
}
