package app.spanda.tools

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import app.spanda.R
import app.spanda.assistant.RunScope
import app.spanda.assistant.ToolResult
import app.spanda.automation.SpandaNotificationListener
import app.spanda.core.nlu.Command
import app.spanda.core.text.FuzzyMatcher
import app.spanda.core.text.MatchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Singleton
class CommTools @Inject constructor(@ApplicationContext private val context: Context) {

    private fun say(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args))

    private fun fail(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args), ok = false)

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    suspend fun run(tool: CommTool, command: Command, run: RunScope): ToolResult = when (tool) {
        CommTool.call_contact -> withContact(command["contact"].orEmpty()) { call(it.name, it.number, run) }
        CommTool.dial_number -> {
            val number = command["number"].orEmpty()
            call(number, number, run)
        }
        CommTool.send_sms -> withContact(command["contact"].orEmpty()) { sms(it, command["text"].orEmpty(), run) }
        CommTool.whatsapp_message ->
            withContact(command["contact"].orEmpty()) { whatsapp(it, command["text"].orEmpty(), run) }
        CommTool.read_notifications -> notifications()
    }

    private data class Contact(val name: String, val number: String, val preferred: Int)

    private suspend fun contacts(): List<Contact> = withContext(Dispatchers.IO) {
        val found = mutableListOf<Contact>()
        context.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.IS_SUPER_PRIMARY, Phone.TYPE),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                val number = cursor.getString(1) ?: continue
                val rank = if (cursor.getInt(2) != 0) 2 else if (cursor.getInt(3) == Phone.TYPE_MOBILE) 1 else 0
                found += Contact(name, number, rank)
            }
        }
        found.groupBy { it.name }.map { (_, numbers) -> numbers.maxByOrNull { it.preferred }!! }
    }

    private suspend fun withContact(spoken: String, then: suspend (Contact) -> ToolResult): ToolResult {
        if (spoken.count { it.isDigit() } >= 7 && spoken.all { it.isDigit() || it in "+ -()" }) {
            return then(Contact(spoken, spoken, 0))
        }
        if (!granted(Manifest.permission.READ_CONTACTS)) return fail(R.string.need_contacts)
        return when (val match = FuzzyMatcher.best(spoken, contacts()) { it.name }) {
            MatchResult.NotFound -> fail(R.string.contact_not_found, spoken)
            is MatchResult.Ambiguous -> fail(R.string.which_one, match.choices.joinToString(", ") { it.name })
            is MatchResult.Found -> then(match.item)
        }
    }

    private suspend fun call(name: String, number: String, run: RunScope): ToolResult {
        val clean = number.filter { it.isDigit() || it == '+' }
        if (clean.length < 3) return fail(R.string.not_understood)
        val uri = Uri.fromParts("tel", clean, null)
        if (!granted(Manifest.permission.CALL_PHONE)) {
            // Without the permission the dialer opens and the person presses the call button.
            return if (context.launch(Intent(Intent.ACTION_DIAL, uri))) say(R.string.dialer_opened, name)
            else fail(R.string.no_app_for_that)
        }
        if (!run.confirm(context.getString(R.string.confirm_call_title, name), clean)) {
            return fail(R.string.not_confirmed)
        }
        return if (context.launch(Intent(Intent.ACTION_CALL, uri))) say(R.string.calling, name)
        else fail(R.string.no_app_for_that)
    }

    private suspend fun sms(contact: Contact, text: String, run: RunScope): ToolResult {
        val number = contact.number.filter { it.isDigit() || it == '+' }
        val telephony = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        if (!granted(Manifest.permission.SEND_SMS) || !telephony) {
            val compose = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                .putExtra("sms_body", text)
            return if (context.launch(compose)) say(R.string.sms_composer, contact.name)
            else fail(R.string.no_app_for_that)
        }
        val title = context.getString(R.string.confirm_sms_title, contact.name)
        if (!run.confirm(title, "$number\n\n$text")) return fail(R.string.not_confirmed)
        run.step(context.getString(R.string.step_sending_sms))
        return when (deliver(number, text)) {
            true -> say(R.string.sms_sent, contact.name)
            false -> fail(R.string.sms_failed)
            null -> fail(R.string.sms_unknown)
        }
    }

    /** True or false once the phone reports the result, null if it never does. */
    @SuppressLint("MissingPermission") // The only caller checks SEND_SMS first.
    private suspend fun deliver(number: String, text: String): Boolean? {
        @Suppress("DEPRECATION")
        val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
        else SmsManager.getDefault()
        val parts = manager.divideMessage(text)
        val action = "app.spanda.SMS_SENT.${UUID.randomUUID()}"
        val result = CompletableDeferred<Boolean>()
        var remaining = parts.size
        var allOk = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK) allOk = false
                if (--remaining == 0) result.complete(allOk)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        return try {
            val sentIntents = ArrayList<PendingIntent>(parts.size)
            repeat(parts.size) { index ->
                sentIntents += PendingIntent.getBroadcast(
                    context,
                    index,
                    Intent(action).setPackage(context.packageName),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
                )
            }
            manager.sendMultipartTextMessage(number, null, parts, sentIntents, null)
            withTimeoutOrNull(SMS_WAIT_MS) { result.await() }
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    /** Opens the chat with the text filled in. Pressing Send inside WhatsApp is left to the person. */
    private fun whatsapp(contact: Contact, text: String, run: RunScope): ToolResult {
        var number = contact.number.filter { it.isDigit() || it == '+' }
        number = when {
            number.startsWith("+") -> number.drop(1)
            number.startsWith("00") -> number.drop(2)
            run.settings.countryCode.isNotBlank() ->
                run.settings.countryCode.filter { it.isDigit() } + number.trimStart('0')
            else -> return fail(R.string.need_country_code)
        }
        val uri = Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}")
        run.step(context.getString(R.string.step_opening, "WhatsApp"))
        val ok = context.launchFirst(
            Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp"),
            Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp.w4b"),
        )
        return if (ok) say(R.string.whatsapp_ready, contact.name) else fail(R.string.whatsapp_missing)
    }

    private fun notifications(): ToolResult {
        val items = SpandaNotificationListener.recent() ?: return fail(R.string.need_notification_access)
        if (items.isEmpty()) return say(R.string.no_notifications)
        val lines = items.joinToString("\n") {
            context.getString(R.string.notification_line, it.app, it.title, it.text)
        }
        return ToolResult(lines)
    }

    private companion object {
        const val SMS_WAIT_MS = 20_000L
    }
}
