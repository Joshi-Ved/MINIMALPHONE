package com.example.minimalphone.domain.model

/** The clocks to choose from. The names are saved, so renaming one resets it for existing users. */
enum class ClockStyle(val label: String, val description: String) {
    DIGITAL_THIN("Thin", "Large, light digits"),
    DIGITAL_STACKED("Stacked", "Bold hours over light minutes"),
    DIGITAL_MONO("Mono", "Evenly spaced terminal digits"),
    ANALOG_HANDS("Hands", "Two hands and nothing else"),
    ANALOG_TICKS("Ticks", "Minute marks and slim hands"),
    ANALOG_SWISS("Swiss", "Bold station-clock face"),
    FLIP("Flip", "Split cards that turn over"),
    DOT_MATRIX("Dot matrix", "Retro LED dot grid"),
}

/** How the home screen looks and what its gestures do. */
data class HomeSettings(
    val clockStyle: ClockStyle = ClockStyle.DIGITAL_THIN,
    val use24Hour: Boolean = true,
    val showSeconds: Boolean = false,
    val showDate: Boolean = true,
    /** Null until the user picks favourites, so the home screen can suggest some. */
    val favourites: List<String>? = null,
    val swipeLeftPackage: String? = null,
    val swipeRightPackage: String? = null,
    val doubleTapToLock: Boolean = false,
    /** Shows the phone's wallpaper behind the home screen instead of a plain background. */
    val showWallpaper: Boolean = true,
) {
    companion object {
        const val MAX_FAVOURITES = 7
    }
}
