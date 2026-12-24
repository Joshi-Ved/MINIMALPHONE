package com.example.minimalphone

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Rect
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Replaces Robolectric's own version, which needs a class that only Android 16 has. */
@Implements(WallpaperManager::class)
class FakeWallpaperManager {
    @Implementation fun isWallpaperSupported(): Boolean = true
    @Implementation fun isSetWallpaperAllowed(): Boolean = allowed

    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun setBitmap(fullImage: Bitmap?, visibleCropHint: Rect?, allowBackup: Boolean, which: Int): Int = 1

    companion object {
        var allowed = true
    }
}
