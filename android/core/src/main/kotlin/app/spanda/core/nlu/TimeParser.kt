package app.spanda.core.nlu

import app.spanda.core.text.Text

data class ClockTime(val hour: Int, val minute: Int, val explicitHalf: Boolean)

/** Parses spoken durations and clock times in English, Hindi and Nepali. */
object TimeParser {
    private val numberWords = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty five" to 45, "fifty" to 50,
        "sixty" to 60, "एक" to 1, "दो" to 2, "दुई" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5,
        "छह" to 6, "छ" to 6, "सात" to 7, "आठ" to 8, "नौ" to 9, "दस" to 10, "पंद्रह" to 15, "पन्ध्र" to 15,
        "बीस" to 20, "तीस" to 30,
    )

    fun number(text: String): Int? {
        val t = Text.latinDigits(text.trim().lowercase())
        return t.toIntOrNull() ?: numberWords[t]
    }

    private val unitSeconds = mapOf(
        "second" to 1, "seconds" to 1, "sec" to 1, "secs" to 1, "सेकंड" to 1, "सेकेन्ड" to 1,
        "minute" to 60, "minutes" to 60, "min" to 60, "mins" to 60, "मिनट" to 60, "मिनेट" to 60,
        "hour" to 3600, "hours" to 3600, "hr" to 3600, "hrs" to 3600, "घंटे" to 3600, "घंटा" to 3600,
        "घण्टा" to 3600, "घन्टा" to 3600,
    )

    /** "1 hour 20 minutes" gives 4800. Returns null unless the whole text is a duration. */
    fun durationSeconds(text: String): Int? {
        var rest = Text.latinDigits(text.trim().lowercase()).replace("half an hour", "30 minutes")
            .replace(Regex("(?<=\\d)(?=[a-z\\u0900-\\u097F])"), " ")
        rest = rest.replace(" and ", " ").replace(",", " ").replace(Regex(" +"), " ").trim()
        val tokens = rest.split(" ").toMutableList()
        var total = 0L
        var i = 0
        var found = false
        while (i < tokens.size) {
            var amount = number(tokens[i]) ?: return null
            var used = 1
            if (i + 1 < tokens.size) {
                val pair = numberWords["${tokens[i]} ${tokens[i + 1]}"]
                if (pair != null) {
                    amount = pair
                    used = 2
                }
            }
            val unit = tokens.getOrNull(i + used)?.let { unitSeconds[it] } ?: return null
            total += amount.toLong() * unit
            i += used + 1
            found = true
        }
        return if (found && total in 1..86_400) total.toInt() else null
    }

    private val timePattern = Regex("^(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?|बजे|बजेको)?$")

    fun clockTime(text: String): ClockTime? {
        var t = Text.latinDigits(text.trim().lowercase()).removeSuffix(" o'clock").trim()
        var half: Boolean? = null
        val morning = listOf("in the morning", "सुबह", "बिहान")
        val evening = listOf("in the evening", "in the afternoon", "at night", "tonight", "शाम", "रात", "बेलुका", "दिउँसो", "दोपहर")
        for (w in morning) if (w in t) { half = false; t = t.replace(w, " ") }
        for (w in evening) if (w in t) { half = true; t = t.replace(w, " ") }
        t = t.replace(Regex(" +"), " ").trim()
        val m = timePattern.find(t) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
        val suffix = m.groupValues[3].replace(".", "")
        if (suffix == "am") half = false
        if (suffix == "pm") half = true
        if (minute > 59 || hour > 23 || (half != null && (hour < 1 || hour > 12))) return null
        if (half == true && hour < 12) hour += 12
        if (half == false && hour == 12) hour = 0
        return ClockTime(hour, minute, half != null || hour > 12 || hour == 0)
    }

    /**
     * Minutes from now until the next time the clock shows [time]. When morning or evening
     * was not said, the nearer of the two is used.
     */
    fun minutesUntil(time: ClockTime, nowHour: Int, nowMinute: Int): Int {
        val now = nowHour * 60 + nowMinute
        val hours = if (time.explicitHalf) listOf(time.hour) else listOf(time.hour % 12, time.hour % 12 + 12)
        return hours.minOf { h ->
            val delta = h * 60 + time.minute - now
            if (delta > 0) delta else delta + 24 * 60
        }
    }
}
