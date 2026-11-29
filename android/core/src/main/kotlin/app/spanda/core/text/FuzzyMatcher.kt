package app.spanda.core.text

import kotlin.math.max
import kotlin.math.min

data class Scored<T>(val item: T, val score: Double)

sealed interface MatchResult<out T> {
    data class Found<T>(val item: T) : MatchResult<T>
    data class Ambiguous<T>(val choices: List<T>) : MatchResult<T>
    data object NotFound : MatchResult<Nothing>
}

object FuzzyMatcher {
    private const val THRESHOLD = 0.74
    private const val AMBIGUITY_GAP = 0.04

    /** Spoken Devanagari names whose transliteration is too far from the real Latin label. */
    val nicknames: Map<String, String> = mapOf(
        "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "वाट्सएप" to "whatsapp", "ह्वाट्सएप" to "whatsapp",
        "यूट्यूब" to "youtube", "युट्युब" to "youtube", "फेसबुक" to "facebook", "इंस्टाग्राम" to "instagram",
        "क्रोम" to "chrome", "कैमरा" to "camera", "क्यामेरा" to "camera", "सेटिंग" to "settings",
        "सेटिंग्स" to "settings", "गैलरी" to "gallery", "ग्यालरी" to "gallery", "मैप" to "maps", "मैप्स" to "maps",
        "म्याप" to "maps", "मैसेंजर" to "messenger", "म्यासेन्जर" to "messenger", "टेलीग्राम" to "telegram",
        "टेलिग्राम" to "telegram", "टिकटॉक" to "tiktok", "टिकटक" to "tiktok", "जीमेल" to "gmail",
        "घड़ी" to "clock", "घडी" to "clock", "कैलकुलेटर" to "calculator", "क्यालकुलेटर" to "calculator",
    )

    private fun canonical(text: String): String {
        val trimmed = text.trim()
        return Text.fold(nicknames[trimmed] ?: trimmed)
    }

    /** Consonant outline, so that "vhatsaep" and "whatsapp" look alike. */
    private fun skeleton(folded: String): String {
        val mapped = folded.replace(" ", "").replace('w', 'v').replace("ph", "f").replace('q', 'k')
            .replace("ck", "k").replace('c', 'k').replace('z', 'j')
        if (mapped.isEmpty()) return mapped
        val rest = mapped.drop(1).filterNot { it in "aeiouyh" }
        return (mapped.first() + rest).fold(StringBuilder()) { acc, c ->
            if (acc.isEmpty() || acc.last() != c) acc.append(c)
            acc
        }.toString()
    }

    fun similarity(query: String, candidate: String): Double {
        val a = canonical(query)
        val b = canonical(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val aJoined = a.replace(" ", "")
        val bJoined = b.replace(" ", "")
        if (aJoined == bJoined) return 0.99
        val words = b.split(" ")
        var best = jaroWinkler(aJoined, bJoined)
        if (a in words) best = max(best, 0.92)
        if (aJoined.length >= 3 && bJoined.startsWith(aJoined)) best = max(best, 0.90)
        if (Text.hasDevanagari(query) != Text.hasDevanagari(candidate)) {
            val sa = skeleton(a)
            val sb = skeleton(b)
            if (sa.length >= 2 && sa == sb) best = max(best, 0.88)
        }
        return best
    }

    fun <T> best(query: String, items: List<T>, label: (T) -> String): MatchResult<T> {
        val ranked = items.map { Scored(it, similarity(query, label(it))) }
            .filter { it.score >= THRESHOLD }
            .sortedByDescending { it.score }
        val top = ranked.firstOrNull() ?: return MatchResult.NotFound
        if (top.score >= 0.99) {
            val exact = ranked.filter { it.score >= 0.99 }.distinctBy { label(it.item).lowercase() }
            return if (exact.size == 1) MatchResult.Found(top.item) else MatchResult.Ambiguous(exact.take(4).map { it.item })
        }
        val close = ranked.filter { top.score - it.score < AMBIGUITY_GAP }.distinctBy { label(it.item).lowercase() }
        return if (close.size == 1) MatchResult.Found(top.item) else MatchResult.Ambiguous(close.take(4).map { it.item })
    }

    private fun jaroWinkler(a: String, b: String): Double {
        val window = max(0, max(a.length, b.length) / 2 - 1)
        val aHit = BooleanArray(a.length)
        val bHit = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            for (j in max(0, i - window)..min(b.length - 1, i + window)) {
                if (!bHit[j] && a[i] == b[j]) {
                    aHit[i] = true
                    bHit[j] = true
                    matches++
                    break
                }
            }
        }
        if (matches == 0) return 0.0
        var k = 0
        var swaps = 0
        for (i in a.indices) {
            if (!aHit[i]) continue
            while (!bHit[k]) k++
            if (a[i] != b[k]) swaps++
            k++
        }
        val m = matches.toDouble()
        val jaro = (m / a.length + m / b.length + (m - swaps / 2.0) / m) / 3.0
        var prefix = 0
        while (prefix < min(4, min(a.length, b.length)) && a[prefix] == b[prefix]) prefix++
        return jaro + prefix * 0.1 * (1 - jaro)
    }
}
