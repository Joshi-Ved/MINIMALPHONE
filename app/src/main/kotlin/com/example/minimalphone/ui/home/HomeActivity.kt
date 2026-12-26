package com.example.minimalphone.ui.home

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.minimalphone.MainActivity
import com.example.minimalphone.R
import com.example.minimalphone.appContainer
import com.example.minimalphone.ui.theme.FocusLiteTheme
import com.example.minimalphone.viewmodel.Screen
import kotlinx.coroutines.delay

/** The phone's home screen, once the user picks FocusLite as the default launcher. */
class HomeActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()
    private var appListOpen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            // Until the setting has loaded, the wallpaper shows, as it does while swiping home.
            val onWallpaper = state?.settings?.home?.showWallpaper ?: true

            FocusLiteTheme(darkTheme = onWallpaper || isSystemInDarkTheme(), clearStatusBar = onWallpaper) {
                HomeBackground(onWallpaper, visible = state != null) {
                    // Back closes the app list, and otherwise does nothing: this is the last screen.
                    BackHandler { appListOpen = false }

                    LaunchedEffect(Unit) {
                        repeatOnLifecycle(Lifecycle.State.RESUMED) {
                            if (appContainer.homeKeeper.beginIfNew()) {
                                Toast.makeText(this@HomeActivity, R.string.home_first_day, Toast.LENGTH_LONG).show()
                            }
                            while (true) {
                                viewModel.refreshUsage()
                                delay(USAGE_REFRESH_MILLIS)
                            }
                        }
                    }

                    state?.let {
                        HomeScreen(
                            state = it,
                            appListOpen = appListOpen,
                            onAppListOpenChange = { open -> appListOpen = open },
                            actions = AppActions(
                                open = viewModel::openApp,
                                toggleFavourite = viewModel::toggleFavourite,
                                setLimit = viewModel::setAppLimit,
                                showInfo = viewModel::openAppInfo,
                            ),
                            onSearchWeb = viewModel::searchWeb,
                            onLockPhone = ::lockPhone,
                            onOpenScreen = ::openScreen,
                        )
                    }
                }
            }
        }
    }

    /** Runs when the home button is pressed while already on the home screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        appListOpen = false
    }

    override fun onStop() {
        super.onStop()
        appListOpen = false
    }

    private fun lockPhone() {
        if (!viewModel.lockPhone()) {
            Toast.makeText(this, "Double-tap to lock needs accessibility access. See FocusLite's settings.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openScreen(screen: Screen) = startActivity(MainActivity.intent(this, screen))

    private companion object {
        const val USAGE_REFRESH_MILLIS = 30_000L
    }
}
