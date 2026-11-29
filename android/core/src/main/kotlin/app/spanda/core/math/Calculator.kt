package app.spanda.core.math

import kotlin.math.abs
import kotlin.math.roundToLong

/** Small, safe arithmetic evaluator. Returns null for anything that is not a sum. */
object Calculator {
    private val words = listOf(
        "multiplied by" to "*", "divided by" to "/", "into" to "*", "times" to "*", "plus" to "+",
        "minus" to "-", "over" to "/", "percent of" to "% *", "जोड़" to "+", "घटा" to "-",
        "गुणा" to "*", "भाग" to "/",
    )

    fun evaluate(expression: String): Double? {
        var s = " ${expression.lowercase()} ".replace('×', '*').replace('÷', '/')
        for ((word, symbol) in words) s = s.replace(" $word ", " $symbol ")
        s = s.replace(Regex("(?<=[\\d)])\\s*x\\s*(?=[\\d(])"), "*").replace(Regex("(?<=\\d),(?=\\d{3})"), "").replace(" ", "")
        if (s.isEmpty() || s.length > 200 || !s.matches(Regex("[0-9+\\-*/%().]+"))) return null
        if (s.none { it in "+-*/%" } || s.none { it.isDigit() }) return null
        val parser = Parser(s)
        val value = parser.expression() ?: return null
        return if (parser.finished() && value.isFinite()) value else null
    }

    fun format(value: Double): String {
        if (abs(value) < 1e15 && value == value.roundToLong().toDouble()) return value.roundToLong().toString()
        return "%.6f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val s: String) {
        private var pos = 0
        private var depth = 0

        fun finished() = pos == s.length

        fun expression(): Double? {
            var value = term() ?: return null
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val right = term() ?: return null
                value = if (op == '+') value + right else value - right
            }
            return value
        }

        private fun term(): Double? {
            var value = factor() ?: return null
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val right = factor() ?: return null
                value = if (op == '*') value * right else value / right
            }
            return value
        }

        private fun factor(): Double? {
            if (++depth > 50) return null
            try {
                if (pos >= s.length) return null
                if (s[pos] == '-') {
                    pos++
                    return factor()?.let { -it }
                }
                var value: Double
                if (s[pos] == '(') {
                    pos++
                    value = expression() ?: return null
                    if (pos >= s.length || s[pos] != ')') return null
                    pos++
                } else {
                    val start = pos
                    while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                    value = s.substring(start, pos).toDoubleOrNull() ?: return null
                }
                while (pos < s.length && s[pos] == '%') {
                    pos++
                    value /= 100.0
                }
                return value
            } finally {
                depth--
            }
        }
    }
}
