package app.spanda.core.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class Risk { LOW, MEDIUM, HIGH }

/** What a feature needs to work. */
enum class Requires { OFFLINE, LAN, INTERNET }

data class ToolSpec(
    val name: String,
    val title: String,
    val risk: Risk,
    val requires: Requires,
    val requiredArgs: List<String>,
    val needsAccessibility: Boolean,
    val example: String,
)

/** The tool list from shared/tools.json. A tool that is not listed here can never run. */
class ToolRegistry(val tools: List<ToolSpec>) {
    private val byName = tools.associateBy { it.name }

    init {
        require(byName.size == tools.size) { "Duplicate tool name in tools.json" }
    }

    fun find(name: String): ToolSpec? = byName[name]

    /** Names of required arguments that are missing or blank. */
    fun missingArgs(spec: ToolSpec, args: Map<String, String>): List<String> =
        spec.requiredArgs.filter { args[it].isNullOrBlank() }

    companion object {
        fun fromJson(document: String): ToolRegistry {
            val root = Json.parseToJsonElement(document).jsonObject
            return ToolRegistry(
                root.getValue("tools").jsonArray.map { element ->
                    val o: JsonObject = element.jsonObject
                    fun text(key: String) = o.getValue(key).jsonPrimitive.content
                    ToolSpec(
                        name = text("name"),
                        title = text("title"),
                        risk = Risk.valueOf(text("risk").uppercase()),
                        requires = Requires.valueOf(text("requires")),
                        requiredArgs = o["args"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                        needsAccessibility = o["accessibility"]?.jsonPrimitive?.content == "true",
                        example = text("example"),
                    )
                },
            )
        }
    }
}
