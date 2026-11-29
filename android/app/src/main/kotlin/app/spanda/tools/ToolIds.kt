package app.spanda.tools

/*
 * Every tool in shared/tools.json belongs to exactly one enum. Each executor uses an
 * exhaustive `when` over its enum, so the compiler rejects an unhandled tool, and a unit
 * test rejects a tool that is missing here.
 */
@Suppress("EnumEntryName")
enum class EngineTool { assistant_control, repeat_last }

@Suppress("EnumEntryName")
enum class PhoneTool {
    open_app, flashlight, volume, brightness, media, open_panel, phone_status, set_alarm, set_timer,
    open_camera, navigate, find_nearby, web_search, youtube_search,
}

@Suppress("EnumEntryName")
enum class CommTool { call_contact, dial_number, send_sms, whatsapp_message, read_notifications }

@Suppress("EnumEntryName")
enum class ProductivityTool {
    add_reminder, list_reminders, cancel_reminders, add_note, read_notes, delete_notes, add_list_item,
    read_list, clear_list,
}

@Suppress("EnumEntryName")
enum class InfoTool { chat, joke, tell_time, calculate, convert_units, weather, wikipedia }

@Suppress("EnumEntryName")
enum class ScreenTool { screen_action, scroll, tap_text, type_text, read_screen }

object ToolIds {
    val all: List<String> = listOf(
        EngineTool.entries, PhoneTool.entries, CommTool.entries, ProductivityTool.entries,
        InfoTool.entries, ScreenTool.entries,
    ).flatten().map { it.name }
}
