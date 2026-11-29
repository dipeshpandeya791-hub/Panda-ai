package app.spanda.core.math

/** Offline unit conversion for length, weight, volume and temperature. */
object UnitConverter {
    private data class Unit_(val kind: String, val factor: Double, val label: String)

    private val units: Map<String, Unit_> = buildMap {
        fun add(kind: String, factor: Double, label: String, vararg names: String) {
            val unit = Unit_(kind, factor, label)
            names.forEach { put(it, unit) }
        }
        add("length", 0.001, "millimetres", "mm", "millimeter", "millimeters", "millimetre", "millimetres")
        add("length", 0.01, "centimetres", "cm", "centimeter", "centimeters", "centimetre", "centimetres")
        add("length", 1.0, "metres", "m", "meter", "meters", "metre", "metres")
        add("length", 1000.0, "kilometres", "km", "kilometer", "kilometers", "kilometre", "kilometres")
        add("length", 0.0254, "inches", "inch", "inches")
        add("length", 0.3048, "feet", "ft", "foot", "feet")
        add("length", 1609.344, "miles", "mile", "miles")
        add("weight", 0.001, "grams", "g", "gram", "grams")
        add("weight", 1.0, "kilograms", "kg", "kilo", "kilos", "kilogram", "kilograms")
        add("weight", 0.45359237, "pounds", "lb", "lbs", "pound", "pounds")
        add("weight", 0.028349523125, "ounces", "oz", "ounce", "ounces")
        add("weight", 0.0116638038, "tola", "tola", "tolas")
        add("volume", 0.001, "millilitres", "ml", "milliliter", "milliliters", "millilitre", "millilitres")
        add("volume", 1.0, "litres", "l", "liter", "liters", "litre", "litres")
        add("volume", 3.785411784, "US gallons", "gallon", "gallons")
        add("temperature", 0.0, "degrees Celsius", "c", "celsius", "centigrade")
        add("temperature", 0.0, "degrees Fahrenheit", "f", "fahrenheit")
        add("temperature", 0.0, "kelvin", "k", "kelvin")
    }

    data class Result(val value: Double, val fromLabel: String, val toLabel: String)

    fun convert(amount: Double, from: String, to: String): Result? {
        val a = units[clean(from)] ?: return null
        val b = units[clean(to)] ?: return null
        if (a.kind != b.kind) return null
        val value = if (a.kind == "temperature") {
            val celsius = when (a.label) {
                "degrees Fahrenheit" -> (amount - 32) * 5 / 9
                "kelvin" -> amount - 273.15
                else -> amount
            }
            when (b.label) {
                "degrees Fahrenheit" -> celsius * 9 / 5 + 32
                "kelvin" -> celsius + 273.15
                else -> celsius
            }
        } else {
            amount * a.factor / b.factor
        }
        return Result(value, a.label, b.label)
    }

    private fun clean(name: String) = name.lowercase().removePrefix("degrees ").removePrefix("degree ").trim()
}
