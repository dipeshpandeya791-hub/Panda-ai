package app.spanda.core.nlu

import app.spanda.core.math.Calculator
import app.spanda.core.text.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One understood request: a tool name and its arguments. */
data class Command(val tool: String, val args: Map<String, String> = emptyMap()) {
    operator fun get(key: String): String? = args[key]
}

/**
 * Offline understanding based on editable pattern files (assets/nlu/<lang>.json).
 *
 * Pattern syntax: `{slot}` captures text, `[words]` is optional, `(a|b)` is a choice.
 * Rules are tried in file order. A rule is skipped when a typed slot does not parse,
 * for example `{duration}` must really be a duration.
 */
class RuleEngine private constructor(private val rules: List<Rule>, private val fillers: List<Regex>) {

    private class Rule(val tool: String, val fixed: Map<String, String>, val regex: Regex, val slots: List<String>)

    fun parse(utterance: String, characterNames: List<String> = emptyList()): Command? {
        var text = Text.tidy(utterance)
        if (text.isEmpty()) return null
        text = stripAddress(text, characterNames)
        var previous: String
        do {
            previous = text
            for (filler in fillers) text = filler.replace(text, "").trim()
        } while (text != previous && text.isNotEmpty())
        if (text.isEmpty()) return null

        for (rule in rules) {
            val match = rule.regex.matchEntire(text) ?: continue
            val args = LinkedHashMap(rule.fixed)
            var valid = true
            rule.slots.forEachIndexed { index, slot ->
                val value = match.groupValues[index + 1].trim()
                if (value.isEmpty() || !accepts(slot, value)) valid = false else args[slot] = value
            }
            if (valid) return Command(rule.tool, args)
        }
        return if (Calculator.evaluate(text) != null) Command("calculate", mapOf("expression" to text)) else null
    }

    /** Removes "hey panda," and similar from the start. */
    private fun stripAddress(text: String, names: List<String>): String {
        var result = text
        for (name in (names + listOf("panda", "spider", "spanda", "पान्डा", "पांडा")).filter { it.isNotBlank() }) {
            val pattern = Regex("^(?:(?:hey|hi|ok|okay|हे|ओई)[ ,]+)?${Regex.escape(name)}[ ,]+", OPTIONS)
            result = pattern.replace(result, "")
        }
        return result.trim()
    }

    private fun accepts(slot: String, value: String): Boolean = when (slot) {
        "duration" -> TimeParser.durationSeconds(value) != null
        "time" -> TimeParser.clockTime(value) != null
        "expression" -> Calculator.evaluate(value) != null
        "amount" -> value.toDoubleOrNull() != null
        "level" -> TimeParser.number(value.removeSuffix("%").trim())?.let { it in 0..100 } == true
        "number" -> value.count { it.isDigit() } >= 3 && value.all { it.isDigit() || it in "+ -()" }
        else -> true
    }

    companion object {
        private val OPTIONS = setOf(RegexOption.IGNORE_CASE)

        // A pattern space is a word break. It matches nothing only at either end of the
        // sentence, or when the space was already used before a skipped optional word.
        private const val WORD_BREAK = "(?:\\s+|(?<=\\s)|^|$|(?=:))"
        private const val DURATION_UNITS = "seconds|second|secs|sec|minutes|minute|mins|min|hours|hour|hrs|hr|" +
            "सेकंड|सेकेन्ड|मिनट|मिनेट|घंटे|घंटा|घण्टा|घन्टा"

        /** Builds one engine from several language files. Earlier files win. */
        fun fromJson(documents: List<String>): RuleEngine {
            val rules = mutableListOf<Rule>()
            val fillers = mutableListOf<Regex>()
            for (document in documents) {
                val root: JsonObject = Json.parseToJsonElement(document).jsonObject
                (root["fillers"] as? JsonArray)?.forEach {
                    fillers += Regex(it.jsonPrimitive.content, OPTIONS)
                }
                for (element in root.getValue("rules").jsonArray) {
                    val rule = element.jsonObject
                    val tool = rule.getValue("tool").jsonPrimitive.content
                    val fixed = (rule["args"] as? JsonObject)?.mapValues { it.value.jsonPrimitive.content }.orEmpty()
                    for (pattern in rule.getValue("patterns").jsonArray) {
                        val (regex, slots) = compile(pattern.jsonPrimitive.content)
                        rules += Rule(tool, fixed, regex, slots)
                    }
                }
            }
            return RuleEngine(rules, fillers)
        }

        internal fun compile(pattern: String): Pair<Regex, List<String>> {
            val slots = mutableListOf<String>()
            val out = StringBuilder()
            var i = 0
            while (i < pattern.length) {
                val c = pattern[i]
                when (c) {
                    '{' -> {
                        val end = pattern.indexOf('}', i)
                        require(end > i) { "Unclosed slot in $pattern" }
                        slots += pattern.substring(i + 1, end)
                        out.append(slotPattern(slots.last(), end == pattern.lastIndex))
                        i = end
                    }
                    '[' -> out.append("(?:")
                    ']' -> out.append(")?")
                    '(' -> out.append("(?:")
                    ')' -> out.append(")")
                    '|' -> out.append('|')
                    ' ' -> out.append(WORD_BREAK)
                    else -> out.append(Regex.escape(c.toString()))
                }
                i++
            }
            return Regex(out.toString(), OPTIONS) to slots
        }

        private fun slotPattern(slot: String, last: Boolean): String = when (slot) {
            "duration" -> "((?:(?:half an|forty five|[^\\s]+?)\\s*(?:$DURATION_UNITS)(?:\\s+and)?\\s*)+)"
            "time" -> "((?:(?:सुबह|शाम|रात|बिहान|बेलुका|दिउँसो|दोपहर)\\s+)?\\d{1,2}(?:[:. ]\\d{2})?" +
                "(?:\\s*(?:a\\.?m\\.?|p\\.?m\\.?|बजेको|बजे|o'clock))?" +
                "(?:\\s+(?:in the morning|in the evening|in the afternoon|at night|tonight))?)"
            "number" -> "([+(]?\\d[\\d +()-]{2,})"
            else -> if (last) "(.+)" else "(.+?)"
        }
    }
}
