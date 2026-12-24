package com.example.minimalphone

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import com.example.minimalphone.domain.usecase.SiteRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteRulesTest {
    @Test
    fun `reads the host from whatever the address bar shows`() {
        assertEquals("instagram.com", SiteRules.hostOf("instagram.com/reels/"))
        assertEquals("www.instagram.com", SiteRules.hostOf("https://www.Instagram.com?x=1"))
        assertEquals("m.youtube.com", SiteRules.hostOf(" m.youtube.com:443/watch?v=1 "))
        assertNull(SiteRules.hostOf("Search or type URL"))
        assertNull(SiteRules.hostOf("what is instagram.com"))
        assertNull(SiteRules.hostOf(""))
    }

    @Test
    fun `finds the app behind a website`() {
        assertEquals(setOf("com.instagram.android", "com.instagram.lite"), SiteRules.packagesFor("www.instagram.com"))
        assertEquals(setOf("com.google.android.youtube"), SiteRules.packagesFor("m.youtube.com"))
        assertEquals(setOf("com.google.android.apps.youtube.music"), SiteRules.packagesFor("music.youtube.com"))
    }

    @Test
    fun `leaves other websites alone, even with similar names`() {
        listOf("google.com", "notinstagram.com", "instagram.com.example.org", "netflix.co", "whatsapp.com")
            .forEach { assertEquals(it, emptySet<String>(), SiteRules.packagesFor(it)) }
    }

    @Test
    fun `knows which apps have a website`() {
        assertTrue(SiteRules.hasWebsite("com.reddit.frontpage"))
        assertFalse(SiteRules.hasWebsite("com.example.unknown"))
    }

    @Test
    fun `a sign-in name in the address does not hide the real site`() =
        assertEquals("reddit.com", SiteRules.hostOf("https://instagram.com@reddit.com/r/all"))

    @Test
    fun `a dot after the address does not get round a block`() = knownBug("AUDIT-12") {
        assertEquals(setOf("com.reddit.frontpage"), SiteRules.packagesFor(SiteRules.hostOf("reddit.com./r/all")!!))
    }
}
