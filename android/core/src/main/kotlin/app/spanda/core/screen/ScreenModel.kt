package app.spanda.core.screen

import app.spanda.core.text.FuzzyMatcher
import app.spanda.core.text.Text

/** A platform-free copy of one visible screen element. */
data class ScreenNode(
    val index: Int,
    val text: String,
    val description: String,
    val viewId: String,
    val clickable: Boolean,
)

object SelectorMatcher {
    /** Words that mean the same button in different app languages. */
    private val synonyms: List<Set<String>> = listOf(
        setOf("send", "भेजें", "भेजो", "पठाउनुहोस्", "पठाउ", "पठाऊ", "enviar", "envoyer"),
        setOf("search", "खोजें", "खोज", "खोज्नुहोस्", "buscar", "rechercher"),
        setOf("back", "वापस", "पछाडि"),
        setOf("ok", "okay", "ठीक है", "ठिक छ"),
        setOf("cancel", "रद्द करें", "रद्द गर्नुहोस्"),
        setOf("next", "आगे", "अर्को"),
    )

    private fun variants(query: String): List<String> {
        val q = query.trim().lowercase()
        return (synonyms.firstOrNull { q in it }?.toList() ?: emptyList()) + q
    }

    /** Matches in this order: visible text, content description, view id; then fuzzy. */
    fun find(query: String, nodes: List<ScreenNode>): ScreenNode? {
        val wanted = variants(query)
        val fields: List<(ScreenNode) -> String> = listOf(
            { it.text },
            { it.description },
            { it.viewId.substringAfterLast('/').replace('_', ' ') },
        )
        for (field in fields) {
            val exact = nodes.filter { node -> field(node).trim().lowercase() in wanted }
            if (exact.isNotEmpty()) return exact.firstOrNull { it.clickable } ?: exact.first()
        }
        if (Text.fold(query).length < 3) return null
        return nodes.asSequence()
            .map { node ->
                node to maxOf(FuzzyMatcher.similarity(query, node.text), FuzzyMatcher.similarity(query, node.description))
            }
            .filter { it.second >= 0.88 }
            .sortedWith(compareByDescending<Pair<ScreenNode, Double>> { it.second }.thenByDescending { it.first.clickable })
            .firstOrNull()?.first
    }
}
