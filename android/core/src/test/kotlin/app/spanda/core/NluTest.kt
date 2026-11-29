package app.spanda.core

import app.spanda.core.nlu.Command
import app.spanda.core.nlu.Conversation
import app.spanda.core.nlu.RuleEngine
import app.spanda.core.nlu.TimeParser
import app.spanda.core.tools.ToolRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val toolsFile = File(System.getProperty("spanda.tools") ?: "../../shared/tools.json")
private val nluDir = File(toolsFile.parentFile.parentFile, "android/app/src/main/assets/nlu")
private val documents = listOf("en", "hi", "ne").map { File(nluDir, "$it.json").readText() }
private val engine = RuleEngine.fromJson(documents)
private val registry = ToolRegistry.fromJson(toolsFile.readText())

class NluTest {
    private fun expect(said: String, tool: String, vararg args: Pair<String, String>) {
        assertEquals("for \"$said\"", Command(tool, mapOf(*args)), engine.parse(said))
    }

    @Test fun english() {
        expect("Hey Panda, open YouTube", "open_app", "app" to "YouTube")
        expect("please open the camera", "open_app", "app" to "camera")
        expect("open theater", "open_app", "app" to "theater")
        expect("open settings app", "open_app", "app" to "settings")
        expect("stop", "assistant_control", "action" to "stop")
        expect("Panda stop!", "assistant_control", "action" to "stop")
        expect("stop the music", "media", "action" to "pause")
        expect("turn on the flashlight", "flashlight", "state" to "on")
        expect("torch off", "flashlight", "state" to "off")
        expect("volume up", "volume", "action" to "up")
        expect("set volume to 40 percent", "volume", "action" to "set", "level" to "40")
        expect("turn on wifi", "open_panel", "panel" to "wifi")
        expect("go back", "screen_action", "action" to "back")
        expect("take a screenshot", "screen_action", "action" to "screenshot")
        expect("scroll down", "scroll", "direction" to "down")
        expect("What's on my screen?", "read_screen")
        expect("tap Search", "tap_text", "target" to "Search")
        expect("type Hello there", "type_text", "text" to "Hello there")
        expect("what time is it?", "tell_time", "what" to "time")
        expect("battery status", "phone_status", "topic" to "battery")
        expect("take a selfie", "open_camera", "mode" to "selfie")
    }

    @Test fun englishWithText() {
        expect("send a text to Alex saying I'll be late, sorry", "send_sms", "contact" to "Alex", "text" to "I'll be late, sorry")
        expect("message Alex on WhatsApp: See you at 5", "whatsapp_message", "contact" to "Alex", "text" to "See you at 5")
        expect("call Mum", "call_contact", "contact" to "Mum")
        expect("call 980-000 0000", "dial_number", "number" to "980-000 0000")
        expect("set a timer for 5 minutes", "set_timer", "duration" to "5 minutes")
        expect("set a 10 minute timer", "set_timer", "duration" to "10 minute")
        expect("set an alarm for 7:30 am", "set_alarm", "time" to "7:30 am")
        expect("wake me up at 6 in the morning", "set_alarm", "time" to "6 in the morning")
        expect("remind me to call in sick in 5 minutes", "add_reminder", "text" to "call in sick", "duration" to "5 minutes")
        expect("remind me in 1 hour and 30 minutes to stretch", "add_reminder", "duration" to "1 hour and 30 minutes", "text" to "stretch")
        expect("remind me to meet Sam at the park at 5 pm", "add_reminder", "text" to "meet Sam at the park", "time" to "5 pm")
        expect("add milk to my shopping list", "add_list_item", "item" to "milk", "list" to "shopping")
        expect("take a note that the gate code changed", "add_note", "text" to "the gate code changed")
        expect("delete all my notes", "delete_notes")
        expect("weather in Kathmandu", "weather", "city" to "Kathmandu")
        expect("what's the weather today", "weather")
        expect("who is Albert Einstein?", "wikipedia", "query" to "Albert Einstein")
        expect("what is 15 percent of 800", "calculate", "expression" to "15 percent of 800")
        expect("12 * 4", "calculate", "expression" to "12 * 4")
        expect("convert 10 km to miles", "convert_units", "amount" to "10", "from" to "km", "to" to "miles")
        expect("play lo-fi beats on YouTube", "youtube_search", "query" to "lo-fi beats")
        expect("navigate to Pokhara", "navigate", "place" to "Pokhara")
        expect("find a nearby pharmacy", "find_nearby", "place" to "pharmacy")
    }

    /** A typed or spoken "yes" must never run anything. Only the Confirm button approves. */
    @Test fun yesIsNotACommand() {
        listOf("yes", "Yes!", "yes please", "ok", "okay", "confirm", "Panda yes", "हो", "हाँ", "हजुर").forEach {
            assertNull("for \"$it\"", engine.parse(it, listOf("Panda")))
        }
    }

    @Test fun hindi() {
        expect("यूट्यूब खोलो", "open_app", "app" to "यूट्यूब")
        expect("टॉर्च चालू करो", "flashlight", "state" to "on")
        expect("आवाज़ कम करो", "volume", "action" to "down")
        expect("राम को कॉल करो", "call_contact", "contact" to "राम")
        expect("राम को मैसेज भेजो मैं आ रहा हूँ", "send_sms", "contact" to "राम", "text" to "मैं आ रहा हूँ")
        expect("५ मिनट का टाइमर लगाओ", "set_timer", "duration" to "5 मिनट")
        expect("कितने बजे हैं", "tell_time", "what" to "time")
        expect("मौसम कैसा है", "weather")
    }

    @Test fun nepali() {
        expect("क्यामेरा खोल", "open_app", "app" to "क्यामेरा")
        expect("टर्च बाल", "flashlight", "state" to "on")
        expect("बत्ती निभाऊ", "flashlight", "state" to "off")
        expect("आमा लाई फोन गर", "call_contact", "contact" to "आमा")
        expect("कति बज्यो", "tell_time", "what" to "time")
        expect("१० मिनेट को टाइमर लगाऊ", "set_timer", "duration" to "10 मिनेट")
        expect("काठमाडौं को मौसम कस्तो छ", "weather", "city" to "काठमाडौं")
    }

    @Test fun unknownIsNotGuessed() {
        assertNull(engine.parse("purple elephants dancing quietly"))
        assertNull(engine.parse(""))
    }

    @Test fun everyRuleUsesAListedToolAndExamplesParse() {
        val used = documents.flatMap { Regex("\"tool\": \"([a-z_]+)\"").findAll(it).map { m -> m.groupValues[1] }.toList() }
        used.forEach { assertTrue("unknown tool $it", registry.find(it) != null) }
        for (tool in registry.tools) {
            val command = engine.parse(tool.example)
            assertEquals("example of ${tool.name}", tool.name, command?.tool)
            assertEquals("args of ${tool.name}", emptyList<String>(), registry.missingArgs(tool, command!!.args))
        }
    }

    @Test fun durationsAndTimes() {
        assertEquals(4800, TimeParser.durationSeconds("1 hour 20 minutes"))
        assertEquals(1800, TimeParser.durationSeconds("half an hour"))
        assertEquals(300, TimeParser.durationSeconds("five minutes"))
        assertNull(TimeParser.durationSeconds("sick in 5 minutes"))
        assertEquals(19, TimeParser.clockTime("7 pm")!!.hour)
        assertEquals(0, TimeParser.clockTime("12 am")!!.hour)
        assertNull(TimeParser.clockTime("25:00"))
        // "at 5" said at 3 pm means 5 pm
        assertEquals(120, TimeParser.minutesUntil(TimeParser.clockTime("5")!!, 15, 0))
        assertEquals(23 * 60, TimeParser.minutesUntil(TimeParser.clockTime("5 pm")!!, 18, 0))
    }

    @Test fun followUps() {
        val talk = Conversation()
        assertEquals(Conversation.Resolution.NothingToRepeat, talk.resolve(Command("repeat_last")))
        assertEquals(Conversation.Resolution.UnknownPerson, talk.resolve(Command("call_contact", mapOf("contact" to "him"))))
        talk.remember(Command("call_contact", mapOf("contact" to "Alex")))
        val resolved = talk.resolve(Command("send_sms", mapOf("contact" to "him", "text" to "hi")))
        assertEquals("Alex", (resolved as Conversation.Resolution.Ready).command["contact"])
        assertEquals(
            "call_contact",
            (talk.resolve(Command("repeat_last")) as Conversation.Resolution.Ready).command.tool,
        )
    }
}
