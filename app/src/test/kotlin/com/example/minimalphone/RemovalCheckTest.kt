package com.example.minimalphone

import com.example.minimalphone.domain.usecase.RemovalCheck
import com.example.minimalphone.domain.usecase.RemovalCheck.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemovalCheckTest {
    private val check = RemovalCheck("FocusLite", "FocusLite sees which app is open", "Uninstall", "Force stop", "Clear storage")

    private fun removing(source: Source, vararg texts: String, screen: String = "") =
        check.appBeingRemoved(source, screen, texts.toList(), lockedLabels = setOf("Instagram"))

    @Test
    fun `stops uninstalling FocusLite and locked apps only`() {
        val question = "Do you want to uninstall this app?"
        assertEquals("FocusLite", removing(Source.INSTALLER, "FocusLite", question))
        assertEquals("Instagram", removing(Source.INSTALLER, "Instagram", question))
        assertNull(removing(Source.INSTALLER, "Calculator", question))
    }

    @Test
    fun `recognises the uninstall screen in any language, but allows updates`() {
        assertEquals("Instagram", removing(Source.INSTALLER, "Instagram", "?", screen = "x.UninstallerActivity"))
        assertNull(removing(Source.INSTALLER, "Instagram", "Do you want to update this app?"))
    }

    @Test
    fun `guards FocusLite's own settings pages and no others`() {
        assertEquals("FocusLite", removing(Source.SETTINGS, "App info", "FocusLite", "FORCE STOP"))
        assertEquals("FocusLite", removing(Source.SETTINGS, "FocusLite sees which app is open so it can"))
        assertNull("the list of apps", removing(Source.SETTINGS, "Apps", "Files", "FocusLite", "Instagram"))
        assertNull("another app's page", removing(Source.SETTINGS, "App info", "Instagram", "Uninstall", "Force stop"))
    }

    @Test
    fun `launchers and stores may show names, but not remove them`() {
        assertNull(removing(Source.OTHER, "FocusLite", "Instagram", "Uninstall"))
        assertEquals("Instagram", removing(Source.OTHER, "Uninstall Instagram?", "Cancel", "OK"))
    }

    @Test
    fun `an ordinary settings page or an empty screen is harmless`() {
        Source.entries.forEach { assertNull(it.name, removing(it)) }
        assertNull(removing(Source.SETTINGS, "Display", "Brightness"))
    }

    @Test
    fun `a locked app with a one-letter name does not stop other apps being uninstalled`() = knownBug("AUDIT-09") {
        val texts = listOf("Netflix", "Do you want to uninstall this app?")
        assertNull(check.appBeingRemoved(Source.INSTALLER, "", texts, lockedLabels = setOf("X")))
    }

    @Test
    fun `clearing FocusLite's storage counts as removing its locks`() {
        assertEquals("FocusLite", removing(Source.SETTINGS, "Storage", "FocusLite", "Clear storage", "Clear cache"))
        assertNull("another app's storage", removing(Source.SETTINGS, "Storage", "Instagram", "Clear storage", "Clear cache"))
    }
}
