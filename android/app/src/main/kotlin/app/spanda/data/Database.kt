package app.spanda.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notes")
data class Note(@PrimaryKey(autoGenerate = true) val id: Long = 0, val text: String, val createdAt: Long)

@Entity(tableName = "list_entries")
data class ListEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val listName: String, val item: String)

@Entity(tableName = "reminders")
data class Reminder(@PrimaryKey(autoGenerate = true) val id: Long = 0, val text: String, val dueAt: Long)

/** What ran and how it ended. Deliberately holds no spoken text, names or message contents. */
@Entity(tableName = "activity_log")
data class ActivityEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val at: Long, val tool: String, val outcome: String)

@Dao
interface SpandaDao {
    @Insert suspend fun addNote(note: Note)

    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    suspend fun notes(): List<Note>

    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun watchNotes(): Flow<List<Note>>

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    @Query("DELETE FROM notes")
    suspend fun deleteAllNotes(): Int

    @Insert suspend fun addListEntry(entry: ListEntry)

    @Query("SELECT * FROM list_entries WHERE listName = :list ORDER BY id")
    suspend fun listEntries(list: String): List<ListEntry>

    @Query("SELECT * FROM list_entries ORDER BY listName, id")
    fun watchListEntries(): Flow<List<ListEntry>>

    @Query("DELETE FROM list_entries WHERE id = :id")
    suspend fun deleteListEntry(id: Long)

    @Query("DELETE FROM list_entries WHERE listName = :list")
    suspend fun clearList(list: String): Int

    @Insert suspend fun addReminder(reminder: Reminder): Long

    @Query("SELECT * FROM reminders ORDER BY dueAt")
    suspend fun reminders(): List<Reminder>

    @Query("SELECT * FROM reminders ORDER BY dueAt")
    fun watchReminders(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun reminder(id: Long): Reminder?

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    @Insert suspend fun log(entry: ActivityEntry)

    @Query("SELECT * FROM activity_log ORDER BY id DESC LIMIT 200")
    fun watchActivity(): Flow<List<ActivityEntry>>

    @Query("DELETE FROM activity_log WHERE id <= (SELECT MAX(id) FROM activity_log) - 500")
    suspend fun trimActivity()
}

@Database(
    entities = [Note::class, ListEntry::class, Reminder::class, ActivityEntry::class],
    version = 1,
    exportSchema = false,
)
abstract class SpandaDatabase : RoomDatabase() {
    abstract fun dao(): SpandaDao
}
