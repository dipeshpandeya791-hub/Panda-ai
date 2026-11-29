package app.spanda.core.text

/** Text helpers shared by command parsing and name matching. */
object Text {
    private const val VIRAMA = '्'
    private const val NUKTA = '़'

    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
    )
    private val vowels = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऍ' to "e", 'ऑ' to "o",
    )
    private val signs = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॅ' to "e", 'ॉ' to "o",
    )

    fun hasDevanagari(text: String): Boolean = text.any { it in 'ऀ'..'ॿ' }

    /** Replaces Devanagari digits with 0-9. */
    fun latinDigits(text: String): String = buildString {
        for (c in text) append(if (c in '०'..'९') ('0' + (c - '०')) else c)
    }

    /** Simple Devanagari to Latin transliteration, good enough for fuzzy name matching. */
    fun transliterate(text: String): String {
        val source = latinDigits(text)
        val out = StringBuilder()
        var i = 0
        while (i < source.length) {
            val c = source[i]
            val consonant = consonants[c]
            when {
                consonant != null -> {
                    out.append(consonant)
                    var j = i + 1
                    if (j < source.length && source[j] == NUKTA) j++
                    val next = source.getOrNull(j)
                    val endsWord = next == null || !(next in 'ऀ'..'ॿ')
                    when {
                        next == VIRAMA -> j++
                        next != null && next in signs -> {
                            out.append(signs.getValue(next))
                            j++
                        }
                        !endsWord -> out.append('a')
                    }
                    i = j
                    continue
                }
                c in vowels -> out.append(vowels.getValue(c))
                c in signs -> out.append(signs.getValue(c))
                c == 'ं' || c == 'ँ' -> out.append('n')
                c == 'ः' -> out.append('h')
                c == VIRAMA || c == NUKTA -> Unit
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    /** Lower-case Latin letters and digits only, single spaces. */
    fun fold(text: String): String {
        val latin = if (hasDevanagari(text)) transliterate(text) else text
        return latin.lowercase()
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .trim()
            .replace(Regex(" +"), " ")
    }

    /** Collapses spaces and removes sentence punctuation at the end. Keeps case for message text. */
    fun tidy(text: String): String =
        latinDigits(text).replace(Regex("\\s+"), " ").trim().trimEnd('.', '?', '!', '।', ',').trim()
}
