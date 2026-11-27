package com.wozeky.watchlog

import java.net.URLEncoder

data class VerifiedGame(val title: String, val year: Int, val slug: String)
data class GameDestination(val url: String, val slug: String?, val label: String)

object TransferGuide {
    // These are public game-page links verified against Backloggd's own public search
    // on 2026-11-27. They are suggestions, not proof of the user's intended edition.
    // No account data, endpoint, cookies, or HTML scraping is used at runtime.
    private val verified = listOf(
        VerifiedGame("Outlast",2013,"outlast"),
        VerifiedGame("Outlast 2",2017,"outlast-ii"),
        VerifiedGame("The Outlast Trials",2024,"the-outlast-trials"),
        VerifiedGame("Outlast: Whistleblower",2014,"outlast-whistleblower"),
        VerifiedGame("Five Nights at Freddy's",2014,"five-nights-at-freddys"),
        VerifiedGame("Five Nights at Freddy's 2",2014,"five-nights-at-freddys-2"),
        VerifiedGame("Five Nights at Freddy's 3",2015,"five-nights-at-freddys-3"),
        VerifiedGame("Five Nights at Freddy's 4",2015,"five-nights-at-freddys-4"),
        VerifiedGame("Five Nights at Freddy's: Sister Location",2016,"five-nights-at-freddys-sister-location"),
        VerifiedGame("Five Nights at Freddy's: Security Breach",2021,"five-nights-at-freddys-security-breach"),
        VerifiedGame("Freddy Fazbear's Pizzeria Simulator",2017,"freddy-fazbears-pizzeria-simulator"),
        VerifiedGame("Grand Theft Auto V",2013,"grand-theft-auto-v"),
        VerifiedGame("Grand Theft Auto IV",2008,"grand-theft-auto-iv"),
        VerifiedGame("Grand Theft Auto: San Andreas",2004,"grand-theft-auto-san-andreas"),
        VerifiedGame("Red Dead Redemption",2010,"red-dead-redemption"),
        VerifiedGame("Red Dead Redemption 2",2018,"red-dead-redemption-2"),
        VerifiedGame("The Last of Us",2013,"the-last-of-us"),
        VerifiedGame("The Last of Us Part I",2022,"the-last-of-us-part-i"),
        VerifiedGame("The Last of Us Part II",2020,"the-last-of-us-part-ii"),
        VerifiedGame("MiSide",2024,"miside"),
        VerifiedGame("Katana Zero",2019,"katana-zero")
    )
    private val byKey = verified.associateBy { Match.key(it.title) }

    fun candidate(query: String): VerifiedGame? = byKey[Match.key(query)]

    // A public search path, percent-encoded as a single path segment.
    fun searchUrl(query: String): String =
        "https://backloggd.com/search/games/" + URLEncoder.encode(query,"UTF-8").replace("+","%20") + "/"

    fun destination(query: String, confirmedSlug: String, forceSearch: Boolean = false): GameDestination {
        val confirmed = confirmedSlug.takeIf { it.isNotBlank() && Match.slug("https://backloggd.com/games/$it/")==it }
        if(!forceSearch && confirmed != null) return GameDestination("https://backloggd.com/games/$confirmed/",confirmed,query)
        val candidate = candidate(query)
        if(!forceSearch && candidate != null) return GameDestination(
            "https://backloggd.com/games/${candidate.slug}/",candidate.slug,"${candidate.title} · ${candidate.year}")
        return GameDestination(searchUrl(query),null,query)
    }

    // Already-completed or deleted records are skipped, even if their state changed on the watch.
    fun nextIndex(ids: List<String>, start: Int, active: Set<String>): Int {
        for(i in start.coerceAtLeast(0) until ids.size) if(ids[i] in active) return i
        return ids.size
    }
}
