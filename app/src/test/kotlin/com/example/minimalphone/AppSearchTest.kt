package com.example.minimalphone

import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.usecase.AppSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppSearchTest {
    private val apps = listOf("Calculator", "Calendar", "Google Maps", "Snapchat", "WhatsApp", "YouTube", "YouTube Music")
        .map { InstalledApp(packageName = it, label = it) }

    private fun opens(query: String, from: List<InstalledApp> = apps) = AppSearch.appToOpen(from, query)?.label
    private fun finds(query: String) = AppSearch.matches(apps, query).map { it.label }

    @Test
    fun `opens the only app the letters can mean, in any case`() {
        assertEquals("WhatsApp", opens("WHAT"))
        assertEquals("WhatsApp", opens("whats app"))
        assertEquals("Google Maps", opens("maps"))
    }

    @Test
    fun `questions are never taken for apps`() {
        listOf("what ", "what i", "what is Claude", "what is the capital of India").forEach { assertNull(it, opens(it)) }
        assertEquals(emptyList<String>(), finds("what is Claude"))
    }

    @Test
    fun `waits while several apps fit or too little is typed`() {
        assertNull(opens("cal"))
        assertNull(opens("wh"))
        assertNull(opens(""))
        assertNull("only in the middle of a name", opens("chat"))
    }

    @Test
    fun `an exact name wins over longer names, even with a trailing space`() {
        assertEquals("YouTube", opens("youtube"))
        assertEquals("YouTube", opens("youtube "))
        assertNull(opens("whatsapp", apps + InstalledApp("clone", "WhatsApp")))
    }

    @Test
    fun `lists the best match first`() {
        assertEquals(listOf("YouTube", "YouTube Music"), finds("youtube"))
        assertEquals(listOf("Calculator", "Calendar"), finds("cal"))
        assertEquals(listOf("Snapchat"), finds("chat"))
        assertEquals(emptyList<String>(), finds(" "))
    }
}
