package com.example.minimalphone.domain.model

/** An app as the user knows it: its package and the name under its icon. */
data class InstalledApp(
    val packageName: String,
    val label: String,
)
