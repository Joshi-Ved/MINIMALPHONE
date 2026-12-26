package com.example.minimalphone.domain.model

/** The screen the user is looking at: its app, and the class of the screen itself. */
data class FrontScreen(val packageName: String, val screenName: String)
