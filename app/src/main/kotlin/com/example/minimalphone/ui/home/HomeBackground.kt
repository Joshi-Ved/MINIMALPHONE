package com.example.minimalphone.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

private const val FADE_MILLIS = 250
private const val DIM = 0.4f

/**
 * Puts the home screen on the phone's wallpaper, or on a plain background. On the wallpaper it fades
 * in each time it opens. The phone shows the same wallpaper while the user swipes home, so the
 * picture stays put and only the clock and apps appear.
 */
@Composable
fun HomeBackground(onWallpaper: Boolean, visible: Boolean, content: @Composable () -> Unit) {
    if (!onWallpaper) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
        return
    }

    val alpha = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                alpha.animateTo(1f, tween(FADE_MILLIS))
                awaitCancellation()
            } finally {
                // Hidden while in the background, so the next opening starts from the bare wallpaper.
                withContext(NonCancellable) { alpha.snapTo(0f) }
            }
        }
    }

    // Greys that suit a black background are too faint on a picture.
    MaterialTheme(MaterialTheme.colorScheme.copy(secondary = Color.White.copy(alpha = 0.8f))) {
        Surface(
            modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
            color = Color.Black.copy(alpha = DIM),
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}
