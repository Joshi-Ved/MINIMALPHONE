package com.example.minimalphone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.minimalphone.ui.AppNavigation
import com.example.minimalphone.ui.theme.FocusLiteTheme
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen

// ─────────────────────────────────────────────────────────────────────────────
// 📘 BEGINNER CONCEPT: What is an Activity?
// ─────────────────────────────────────────────────────────────────────────────
// An Activity is the ENTRY POINT of an Android app — it is the "window" that
// appears on screen.  Every app needs at least one Activity.
//
// FocusLite has three, because each one is opened by something different:
//   • MainActivity  — the app itself, opened from its icon.
//   • HomeActivity  — the phone's home screen, opened by the home button.
//   • BlockActivity — the screen that covers a blocked app.
//
// Inside each one, Jetpack Compose draws all the screens (no Fragments or XML).
// ComponentActivity is the base class that adds Compose support via
// setContent { }.
// ─────────────────────────────────────────────────────────────────────────────

/** The app itself: hosts [AppNavigation], and opens the screen named in the intent, if any. */
class MainActivity : ComponentActivity() {

    private val viewModel: FocusViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openRequestedScreen(intent)

        setContent {
            FocusLiteTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppNavigation(viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequestedScreen(intent)
    }

    private fun openRequestedScreen(intent: Intent) {
        val name = intent.getStringExtra(EXTRA_SCREEN) ?: return
        Screen.entries.firstOrNull { it.name == name }?.let(viewModel::open)
    }

    companion object {
        private const val EXTRA_SCREEN = "extra_screen"

        /** Returns an intent that opens the app on [screen], from any context. */
        fun intent(context: Context, screen: Screen): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_SCREEN, screen.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
