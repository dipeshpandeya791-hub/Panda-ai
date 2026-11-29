package app.spanda.tools

import android.content.Context
import android.text.format.DateUtils
import app.spanda.R
import app.spanda.assistant.RunScope
import app.spanda.assistant.ToolResult
import app.spanda.core.nlu.Command
import app.spanda.core.nlu.TimeParser
import app.spanda.data.ListEntry
import app.spanda.data.Note
import app.spanda.data.Reminder
import app.spanda.data.SpandaDao
import app.spanda.reminders.ReminderScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProductivityTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: SpandaDao,
    private val scheduler: ReminderScheduler,
) {
    private fun say(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args))

    private fun fail(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args), ok = false)

    private fun listLabel(list: String) =
        context.getString(if (list == "shopping") R.string.shopping_list else R.string.todo_list)

    suspend fun run(tool: ProductivityTool, command: Command, run: RunScope): ToolResult {
        val list = command["list"].orEmpty()
        return when (tool) {
            ProductivityTool.add_reminder -> addReminder(command)
            ProductivityTool.list_reminders -> {
                val reminders = dao.reminders()
                if (reminders.isEmpty()) say(R.string.no_reminders)
                else ToolResult(reminders.joinToString("\n") { "${it.text}: ${describe(it.dueAt)}" })
            }
            ProductivityTool.cancel_reminders -> {
                val reminders = dao.reminders()
                when {
                    reminders.isEmpty() -> say(R.string.no_reminders)
                    !run.confirm(
                        context.getString(R.string.confirm_delete_title),
                        context.getString(R.string.confirm_delete_reminders, reminders.size),
                    ) -> fail(R.string.not_confirmed)
                    else -> {
                        reminders.forEach {
                            scheduler.cancel(it.id)
                            dao.deleteReminder(it.id)
                        }
                        say(R.string.deleted)
                    }
                }
            }
            ProductivityTool.add_note -> {
                dao.addNote(Note(text = command["text"].orEmpty(), createdAt = System.currentTimeMillis()))
                say(R.string.note_saved)
            }
            ProductivityTool.read_notes -> {
                val notes = dao.notes()
                if (notes.isEmpty()) say(R.string.no_notes)
                else ToolResult(notes.take(10).joinToString("\n") { it.text })
            }
            ProductivityTool.delete_notes -> {
                val count = dao.notes().size
                when {
                    count == 0 -> say(R.string.no_notes)
                    !run.confirm(
                        context.getString(R.string.confirm_delete_title),
                        context.getString(R.string.confirm_delete_notes, count),
                    ) -> fail(R.string.not_confirmed)
                    else -> {
                        dao.deleteAllNotes()
                        say(R.string.deleted)
                    }
                }
            }
            ProductivityTool.add_list_item -> {
                val item = command["item"].orEmpty()
                dao.addListEntry(ListEntry(listName = list, item = item))
                say(R.string.item_added, item, listLabel(list))
            }
            ProductivityTool.read_list -> {
                val entries = dao.listEntries(list)
                if (entries.isEmpty()) say(R.string.list_empty, listLabel(list))
                else ToolResult(entries.joinToString(", ") { it.item })
            }
            ProductivityTool.clear_list -> {
                val count = dao.listEntries(list).size
                when {
                    count == 0 -> say(R.string.list_empty, listLabel(list))
                    !run.confirm(
                        context.getString(R.string.confirm_delete_title),
                        context.getString(R.string.confirm_clear_list, count, listLabel(list)),
                    ) -> fail(R.string.not_confirmed)
                    else -> {
                        dao.clearList(list)
                        say(R.string.deleted)
                    }
                }
            }
        }
    }

    private suspend fun addReminder(command: Command): ToolResult {
        val text = command["text"].orEmpty()
        val now = System.currentTimeMillis()
        val duration = command["duration"]?.let(TimeParser::durationSeconds)
        val due = if (duration != null) {
            now + duration * 1000L
        } else {
            val time = command["time"]?.let(TimeParser::clockTime) ?: return fail(R.string.reminder_needs_time)
            val calendar = Calendar.getInstance()
            val minutes = TimeParser.minutesUntil(
                time,
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
            )
            calendar.add(Calendar.MINUTE, minutes)
            calendar.set(Calendar.SECOND, 0)
            calendar.timeInMillis
        }
        val reminder = Reminder(text = text, dueAt = due)
        val id = dao.addReminder(reminder)
        val exact = scheduler.schedule(reminder.copy(id = id))
        val base = context.getString(R.string.reminder_set, describe(due))
        return ToolResult(
            base,
            detail = when {
                !scheduler.notificationsAllowed() -> context.getString(R.string.reminder_needs_notifications)
                !exact -> context.getString(R.string.reminder_inexact)
                else -> null
            },
        )
    }

    private fun describe(at: Long): String = DateUtils.formatDateTime(
        context,
        at,
        DateUtils.FORMAT_SHOW_TIME or if (DateUtils.isToday(at)) 0 else DateUtils.FORMAT_SHOW_DATE,
    )
}
