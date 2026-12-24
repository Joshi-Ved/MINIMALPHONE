package com.example.minimalphone.util

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.io.IOException

/**
 * Makes the home wallpaper plain black, like FocusLite's background. With swipe navigation, the
 * phone's own launcher runs the swipe home and shows the wallpaper until FocusLite opens, so any
 * picture there appears as a flash. The lock screen is left alone. Returns false if refused.
 */
fun Context.setPlainWallpaper(): Boolean {
    val manager = WallpaperManager.getInstance(this)
    if (!manager.isWallpaperSupported || !manager.isSetWallpaperAllowed) return false
    val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
    return try {
        manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM) != 0
    } catch (_: IOException) {
        false
    }
}

private const val SIZE = 64
