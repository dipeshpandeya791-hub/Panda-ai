package app.spanda.core.nlu

/** Short-lived context for follow-ups such as "call him" or "do that again". Never saved. */
class Conversation {
    private var lastCommand: Command? = null
    private var lastContact: String? = null

    private val pronouns = setOf(
        "him", "her", "them", "that person", "उसे", "उसको", "उन्हें", "उन", "उहाँ", "उहाँलाई", "उनलाई", "उस", "उनी",
    )
    private val repeatable = setOf("repeat_last")

    sealed interface Resolution {
        data class Ready(val command: Command) : Resolution
        data object NothingToRepeat : Resolution
        data object UnknownPerson : Resolution
    }

    fun resolve(command: Command): Resolution {
        if (command.tool in repeatable) {
            return lastCommand?.let { Resolution.Ready(it) } ?: Resolution.NothingToRepeat
        }
        val contact = command["contact"] ?: return Resolution.Ready(command)
        if (contact.lowercase() !in pronouns) return Resolution.Ready(command)
        val known = lastContact ?: return Resolution.UnknownPerson
        return Resolution.Ready(command.copy(args = command.args + ("contact" to known)))
    }

    fun remember(command: Command) {
        if (command.tool !in setOf("stop", "repeat_last")) lastCommand = command
        command["contact"]?.let { lastContact = it }
    }

    fun forget() {
        lastCommand = null
        lastContact = null
    }
}
