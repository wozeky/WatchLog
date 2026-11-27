package com.wozeky.watchlog

import org.junit.Assert.*
import org.junit.Test

class TransferGuideTest {
    @Test fun knownAliasesResolveVerifiedPublicPages() {
        assertEquals("freddy-fazbears-pizzeria-simulator",TransferGuide.destination("FNAF 6","").slug)
        assertEquals("outlast-ii",TransferGuide.destination("Outlast II","").slug)
        assertEquals("red-dead-redemption-2",TransferGuide.destination("rdr2","").slug)
        assertEquals("grand-theft-auto-v",TransferGuide.destination("GTA 5","").slug)
    }
    @Test fun ambiguousOrUnknownTitlesUsePublicSearch() {
        assertNull(TransferGuide.candidate("outlst")) // A typo needs explicit candidate selection.
        assertNull(TransferGuide.destination("outlst","").slug)
        assertEquals("https://backloggd.com/search/games/A%20%26%20B%2F%3F/",TransferGuide.searchUrl("A & B/?"))
        assertNull(TransferGuide.destination("GTA 5","",true).slug)
    }
    @Test fun explicitLinkTakesPriorityButInvalidSlugNeverLeavesOfficialDomain() {
        val changed=TransferGuide.destination("GTA 5","grand-theft-auto-v--1")
        assertEquals("https://backloggd.com/games/grand-theft-auto-v--1/",changed.url)
        assertEquals("https://backloggd.com/search/games/Unknown/",TransferGuide.destination("Unknown","../../login").url)
    }
    @Test fun queueSkipsFinishedMissingAndSkippedGames() {
        val ids=listOf("a","b","c","d")
        assertEquals(1,TransferGuide.nextIndex(ids,0,setOf("b","d")))
        assertEquals(3,TransferGuide.nextIndex(ids,2,setOf("b","d")))
        assertEquals(4,TransferGuide.nextIndex(ids,4,setOf("a","b")))
    }
}
