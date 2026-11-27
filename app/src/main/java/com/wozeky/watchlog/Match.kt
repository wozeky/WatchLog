package com.wozeky.watchlog

import java.text.Normalizer
import java.util.Locale
import java.util.UUID

data class Candidate(val title: String, val aliases: List<String> = emptyList())

object Match {
    fun normalize(s: String): String {
        val folded = Normalizer.normalize(s.lowercase(Locale.ROOT).replace('ı','i'), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return folded.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
            .replace(Regex("\\s+"), " ")
    }
    private val catalog = listOf(
        Candidate("Five Nights at Freddy's", listOf("fnaf", "fnaf 1")),
        Candidate("Five Nights at Freddy's 2", listOf("fnaf 2", "fnaf2")),
        Candidate("Five Nights at Freddy's 3", listOf("fnaf 3", "fnaf3")),
        Candidate("Five Nights at Freddy's 4", listOf("fnaf 4", "fnaf4")),
        Candidate("Five Nights at Freddy's: Sister Location", listOf("fnaf 5", "fnaf5", "sister location")),
        Candidate("Freddy Fazbear's Pizzeria Simulator", listOf("fnaf 6", "fnaf6", "pizzeria simulator")),
        Candidate("Five Nights at Freddy's: Security Breach", listOf("fnaf sb", "security breach")),
        Candidate("Outlast"), Candidate("Outlast 2", listOf("outlast ii")),
        Candidate("The Outlast Trials", listOf("outlast 3", "outlast trials")), Candidate("Outlast: Whistleblower", listOf("whistleblower")),
        Candidate("Grand Theft Auto V", listOf("gta v", "gta 5", "gta5")),
        Candidate("Grand Theft Auto IV", listOf("gta 4", "gta iv")),
        Candidate("Grand Theft Auto: San Andreas", listOf("gta sa", "gta san andreas")),
        Candidate("Red Dead Redemption 2", listOf("rdr2", "rdr 2")), Candidate("Red Dead Redemption", listOf("rdr")),
        Candidate("Cyberpunk 2077", listOf("cp2077", "cyberpunk")),
        Candidate("The Last of Us", listOf("tlou", "tlou 1")), Candidate("The Last of Us Part I", listOf("tlou remake", "tlou part 1")),
        Candidate("The Last of Us Part II", listOf("tlou2", "tlou 2")),
        Candidate("God of War", listOf("gow")), Candidate("God of War Ragnarök", listOf("gow ragnarok")),
        Candidate("Resident Evil 2", listOf("re2", "re 2")), Candidate("Resident Evil 4", listOf("re4", "re 4")),
        Candidate("Resident Evil 7: Biohazard", listOf("re7")), Candidate("Resident Evil Village", listOf("re8")),
        Candidate("Silent Hill 2", listOf("sh2")), Candidate("Detroit: Become Human", listOf("dbh", "detroit")),
        Candidate("Life Is Strange", listOf("lis")), Candidate("Life Is Strange 2", listOf("lis2")),
        Candidate("Half-Life", listOf("hl")), Candidate("Half-Life 2", listOf("hl2", "hl 2")),
        Candidate("Portal"), Candidate("Portal 2"), Candidate("Hollow Knight", listOf("hk")),
        Candidate("Hollow Knight: Silksong", listOf("silksong")), Candidate("Katana Zero"),
        Candidate("Undertale"), Candidate("Deltarune"), Candidate("MiSide"), Candidate("Minecraft"),
        Candidate("Terraria"), Candidate("Fortnite"), Candidate("Valorant"), Candidate("Roblox"),
        Candidate("Elden Ring", listOf("er")), Candidate("Dark Souls III", listOf("ds3")),
        Candidate("Sekiro: Shadows Die Twice", listOf("sekiro")), Candidate("Bloodborne"),
        Candidate("The Witcher 3: Wild Hunt", listOf("witcher 3", "tw3")), Candidate("Alan Wake 2", listOf("aw2")),
        Candidate("Death Stranding"), Candidate("Control"), Candidate("A Way Out"), Candidate("It Takes Two"),
        Candidate("Little Nightmares"), Candidate("Little Nightmares II", listOf("little nightmares 2")),
        Candidate("SOMA"), Candidate("Amnesia: The Dark Descent", listOf("amnesia")),
        Candidate("Subnautica"), Candidate("Doki Doki Literature Club!", listOf("ddlc")),
        Candidate("The Walking Dead", listOf("twd")), Candidate("Until Dawn"),
        Candidate("The Stanley Parable"), Candidate("Firewatch"), Candidate("Inside"),
        Candidate("Limbo"), Candidate("Celeste"), Candidate("Hades"), Candidate("Stardew Valley"),
        Candidate("Counter-Strike 2", listOf("cs2", "cs 2")), Candidate("Counter-Strike: Global Offensive", listOf("csgo", "cs go")),
        Candidate("League of Legends", listOf("lol")), Candidate("Mobile Legends: Bang Bang", listOf("mlbb")),
        Candidate("Call of Duty: Modern Warfare", listOf("cod mw")), Candidate("Call of Duty: Black Ops", listOf("cod bo"))
    )
    fun exactTitle(s: String): String? {
        val n = normalize(s)
        return catalog.filter { (listOf(it.title) + it.aliases).any { t -> normalize(t) == n } }
            .singleOrNull()?.title
    }
    fun key(s: String): String = normalize(exactTitle(s) ?: s)
    fun id(s: String): String = UUID.nameUUIDFromBytes(key(s).toByteArray(Charsets.UTF_8)).toString()
    fun split(s: String): List<String> = s.split(Regex("[;,\\r\\n]+")).map { it.trim() }.filter { it.isNotBlank() }
        .distinctBy(::key)
    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val cur = IntArray(b.length + 1)
            cur[0] = i + 1
            for (j in b.indices) cur[j+1] = minOf(cur[j] + 1, prev[j+1] + 1, prev[j] + if (a[i] == b[j]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }
    fun suggestions(s: String, learned: List<String> = emptyList()): List<String> {
        val n = normalize(s)
        if (n.isEmpty()) return emptyList()
        return (catalog + learned.map { Candidate(it) }).distinctBy { normalize(it.title) }.mapNotNull { c ->
            val score = (listOf(c.title) + c.aliases).maxOf { t ->
                val x = normalize(t)
                when {
                    x == n -> 1.0
                    n.length >= 3 && (x.startsWith("$n ") || x.contains(" $n ")) -> 0.84
                    n.length >= 4 -> 1.0 - distance(n,x).toDouble() / maxOf(n.length,x.length)
                    else -> 0.0
                }
            }
            if (score >= 0.70) c.title to score else null
        }.sortedWith(compareByDescending<Pair<String,Double>> { it.second }.thenBy { it.first })
            .take(5).map { it.first }
    }
    // Only explicit canonical game-page links; never trust a supplied arbitrary domain.
    fun slug(raw: String): String? = Regex(
        "^https://(?:www\\.)?backloggd\\.com/games/([a-z0-9][a-z0-9-]{0,199})/?(?:[?#][^\\s]*)?$",
        RegexOption.IGNORE_CASE
    ).matchEntire(raw.trim())?.groupValues?.get(1)?.lowercase(Locale.ROOT)
}
