package com.wozeky.watchlog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    @Test fun catalogUrlUsesOnlyPublicEndpointAndEncodesQuery() {
        val url=CatalogApi.url(linkedMapOf("action" to "wbsearchentities","search" to "A&B /?"))
        assertEquals("https://www.wikidata.org/w/api.php?action=wbsearchentities&search=A%26B+%2F%3F",url)
    }
    @Test fun onlyUniqueExactResultIsPreselected() {
        val rdr=CatalogGame("Red Dead Redemption 2","2018 game","red-dead-redemption-2")
        assertEquals(rdr,CatalogApi.exactCandidate("RDR2",listOf(rdr)))
        assertNull(CatalogApi.exactCandidate("RDR",listOf(rdr)))
        assertNull(CatalogApi.exactCandidate("RDR2",listOf(rdr,CatalogGame("Red Dead Redemption","2010 game","red-dead-redemption"))))
    }
    @Test fun mapsOnlyValidIgdbGameClaims() {
        val items=listOf(
            JSONObject("""{"id":"Q1","label":"Outlast","description":"2013 video game"}"""),
            JSONObject("""{"id":"Q2","label":"Outlast","description":"other item"}""")
        )
        val entities=JSONObject("""{
          "Q1":{"claims":{"P5794":[
            {"rank":"normal","mainsnak":{"datavalue":{"value":"outlast"}}},
            {"rank":"deprecated","mainsnak":{"datavalue":{"value":"old-outlast"}}},
            {"rank":"normal","mainsnak":{"datavalue":{"value":"../../login"}}}
          ]}},
          "Q2":{"claims":{}}
        }""")
        val games=CatalogApi.candidates(items,entities)
        assertEquals(listOf(CatalogGame("Outlast","2013 video game","outlast")),games)
    }
}
