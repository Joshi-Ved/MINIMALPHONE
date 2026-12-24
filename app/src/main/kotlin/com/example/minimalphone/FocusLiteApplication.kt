package com.example.minimalphone

import android.app.Application

/** The application object. It owns the one [AppContainer]. */
class FocusLiteApplication : Application() {
    val appContainer: AppContainer by lazy {
        AppContainer(this)
    }
}
