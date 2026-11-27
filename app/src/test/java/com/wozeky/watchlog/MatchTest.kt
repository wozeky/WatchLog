package com.wozeky.watchlog

import org.junit.Assert.*
import org.junit.Test

class MatchTest {
    @Test fun aliases() {
        assertEquals(Match.id("FNAF 6"), Match.id("Freddy Fazbear's Pizzeria Simulator"))
        assertEquals(Match.id("GTA 5"), Match.id("Grand Theft Auto V"))
        assertNotEquals(Match.id("GTA 5"), Match.id("GTA IV"))
        assertEquals("gorus",Match.normalize("GÖRÜŞ"))
    }
    @Test fun typosAndAmbiguity() {
        assertTrue(Match.suggestions("outlst").contains("Outlast"))
        assertTrue(Match.suggestions("Outlast").containsAll(listOf("Outlast","Outlast 2")))
        assertTrue(Match.suggestions("zzzzzzzzzzzzzzzzzz").isEmpty())
    }
    @Test fun batch() {
        assertEquals(listOf("GTA 5","Outlast"),Match.split("GTA 5, Outlast"))
        assertEquals(listOf("GTA 5","Outlast"),Match.split("GTA 5; gta v\nOutlast\n"))
    }
    @Test fun canonicalUrls() {
        assertEquals("outlast",Match.slug("https://backloggd.com/games/outlast/?x=1"))
        assertNull(Match.slug("https://backloggd.com.evil.example/games/outlast/"))
        assertNull(Match.slug("https://backloggd.com/u/example/"))
        assertNull(Match.slug("http://backloggd.com/games/outlast"))
    }
}
