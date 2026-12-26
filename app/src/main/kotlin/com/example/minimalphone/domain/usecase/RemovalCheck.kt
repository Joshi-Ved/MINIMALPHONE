package com.example.minimalphone.domain.usecase

/**
 * Recognises system screens that would get rid of a lock before midnight: uninstalling an app, and
 * force-stopping FocusLite, clearing its storage or turning off its accessibility service.
 */
class RemovalCheck(
    private val ownLabel: String,
    private val ownServiceDescription: String,
    /** The phone's own words for "Uninstall", "Force stop" and "Clear storage", in its language. */
    private val uninstallWord: String,
    private val forceStopWord: String,
    private val clearStorageWord: String,
) {
    /** The kind of system app a screen belongs to, which decides how strictly its text is matched. */
    enum class Source { INSTALLER, SETTINGS, OTHER }

    /**
     * Returns the label of the app being removed, or null if the screen is harmless.
     * [lockedLabels] are the apps locked today. They may be viewed in settings, but not uninstalled.
     */
    fun appBeingRemoved(
        source: Source,
        screenName: String,
        texts: List<String>,
        lockedLabels: Set<String>,
    ): String? {
        val labels = lockedLabels + ownLabel
        return when (source) {
            // The installer also shows app updates, which are fine.
            Source.INSTALLER -> labels.firstOrNull { label -> texts.any { it.has(label) } }
                ?.takeIf { "uninstall" in screenName.lowercase() || texts.any { it.has(uninstallWord) } }

            Source.SETTINGS -> ownLabel.takeIf {
                texts.any { it.has(ownServiceDescription) } ||
                    texts.any { it.isSame(ownLabel) } &&
                    texts.any { it.isSame(uninstallWord) || it.isSame(forceStopWord) || it.isSame(clearStorageWord) }
            }

            // Launchers and app stores show names all the time, so one sentence must hold both.
            Source.OTHER -> labels.firstOrNull { label -> texts.any { it.has(label) && it.has(uninstallWord) } }
        }
    }

    private fun String.has(other: String) = contains(other, ignoreCase = true)
    private fun String.isSame(other: String) = trim().equals(other, ignoreCase = true)
}
