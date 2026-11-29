package app.spanda.tools

import android.content.Context
import android.text.format.DateFormat
import app.spanda.BuildInfo
import app.spanda.R
import app.spanda.assistant.RunScope
import app.spanda.assistant.ToolResult
import app.spanda.character.CharacterHub
import app.spanda.core.math.Calculator
import app.spanda.core.math.UnitConverter
import app.spanda.core.nlu.Command
import app.spanda.core.text.Text
import app.spanda.data.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

@Singleton
class InfoTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val hub: CharacterHub,
    private val settingsStore: SettingsStore,
) {
    private fun say(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args))

    private fun fail(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args), ok = false)

    suspend fun run(tool: InfoTool, command: Command, run: RunScope): ToolResult = when (tool) {
        InfoTool.chat -> when (command["topic"]) {
            "greeting" -> say(R.string.chat_greeting, run.settings.name)
            "identity" -> say(R.string.chat_identity, run.settings.name)
            "how_are_you" -> say(R.string.chat_how_are_you)
            "thanks" -> say(R.string.chat_thanks)
            else -> say(R.string.chat_help)
        }
        InfoTool.joke -> ToolResult(context.resources.getStringArray(R.array.jokes).random())
        InfoTool.tell_time -> {
            val now = Date()
            if (command["what"] == "date") {
                say(R.string.date_is, DateFormat.getLongDateFormat(context).format(now))
            } else {
                say(R.string.time_is, DateFormat.getTimeFormat(context).format(now))
            }
        }
        InfoTool.calculate -> {
            val value = Calculator.evaluate(command["expression"].orEmpty())
            if (value == null) fail(R.string.cannot_calculate) else say(R.string.answer_is, Calculator.format(value))
        }
        InfoTool.convert_units -> {
            val amount = command["amount"]?.toDoubleOrNull()
            val result = amount?.let {
                UnitConverter.convert(it, command["from"].orEmpty(), command["to"].orEmpty())
            }
            if (amount == null || result == null) {
                fail(R.string.cannot_convert)
            } else {
                say(
                    R.string.converted,
                    Calculator.format(amount),
                    result.fromLabel,
                    Calculator.format(result.value),
                    result.toLabel,
                )
            }
        }
        InfoTool.weather -> weather(command["city"], run)
        InfoTool.wikipedia -> wikipedia(command["query"].orEmpty(), run)
    }

    private class HttpFailure(val code: Int) : IOException("HTTP $code")

    private suspend fun getJson(url: HttpUrl): String = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).header("User-Agent", BuildInfo.USER_AGENT).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try {
                        if (!it.isSuccessful) throw HttpFailure(it.code)
                        val body = it.body.string()
                        if (continuation.isActive) continuation.resume(body)
                    } catch (e: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            }
        })
    }

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.number(key: String): Int? = text(key)?.toDoubleOrNull()?.roundToInt()

    private fun saved(lastWeather: String, otherwise: Int): ToolResult =
        if (lastWeather.isBlank()) fail(otherwise) else say(R.string.weather_saved, lastWeather)

    private suspend fun weather(spokenCity: String?, run: RunScope): ToolResult {
        val settings = run.settings
        if (!settings.onlineFeatures) return saved(settings.lastWeather, R.string.online_features_off)
        if (!hub.online.value) return saved(settings.lastWeather, R.string.weather_offline)
        val city = spokenCity?.takeIf { it.isNotBlank() } ?: settings.weatherCity
        if (city.isBlank()) return fail(R.string.weather_need_city)
        return try {
            run.sending("api.open-meteo.com") {
                // The place search works best with Latin spelling.
                val name = if (Text.hasDevanagari(city)) Text.transliterate(city) else city
                val search = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
                    .addQueryParameter("name", name)
                    .addQueryParameter("count", "1")
                    .build()
                val place = parse(getJson(search))["results"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?: return@sending fail(R.string.weather_no_place, city)
                val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
                    .addQueryParameter("latitude", place.text("latitude").orEmpty())
                    .addQueryParameter("longitude", place.text("longitude").orEmpty())
                    .addQueryParameter("current", "temperature_2m,weather_code")
                    .addQueryParameter("daily", "temperature_2m_max,temperature_2m_min,precipitation_probability_max")
                    .addQueryParameter("forecast_days", "1")
                    .addQueryParameter("timezone", "auto")
                    .build()
                val forecast = parse(getJson(url))
                val current = forecast.getValue("current").jsonObject
                val daily = forecast.getValue("daily").jsonObject
                fun today(key: String) =
                    daily[key]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.roundToInt()
                val report = context.getString(
                    R.string.weather_report,
                    place.text("name") ?: city,
                    context.getString(sky(current.number("weather_code") ?: -1)),
                    current.number("temperature_2m") ?: 0,
                    today("temperature_2m_max") ?: 0,
                    today("temperature_2m_min") ?: 0,
                    today("precipitation_probability_max") ?: 0,
                )
                settingsStore.update { it.copy(lastWeather = report) }
                ToolResult(report, detail = context.getString(R.string.weather_credit))
            }
        } catch (e: HttpFailure) {
            saved(settings.lastWeather, if (e.code == 429) R.string.rate_limited else R.string.service_down)
        } catch (_: IOException) {
            saved(settings.lastWeather, R.string.service_down)
        } catch (_: SerializationException) {
            saved(settings.lastWeather, R.string.service_down)
        } catch (_: IllegalArgumentException) {
            saved(settings.lastWeather, R.string.service_down)
        } catch (_: NoSuchElementException) {
            saved(settings.lastWeather, R.string.service_down)
        }
    }

    // WMO weather codes as used by Open-Meteo.
    private fun sky(code: Int): Int = when (code) {
        0 -> R.string.sky_clear
        1, 2, 3 -> R.string.sky_cloudy
        45, 48 -> R.string.sky_fog
        in 51..67, in 80..82 -> R.string.sky_rain
        in 71..77, 85, 86 -> R.string.sky_snow
        in 95..99 -> R.string.sky_storm
        else -> R.string.sky_unknown
    }

    private suspend fun wikipedia(query: String, run: RunScope): ToolResult {
        if (!run.settings.onlineFeatures) return fail(R.string.online_features_off)
        val language = when {
            !Text.hasDevanagari(query) -> "en"
            run.settings.voiceLanguage.startsWith("ne") -> "ne"
            else -> "hi"
        }
        val host = "$language.wikipedia.org"
        return try {
            run.sending(host) {
                val search = "https://$host/w/api.php".toHttpUrl().newBuilder()
                    .addQueryParameter("action", "opensearch")
                    .addQueryParameter("search", query)
                    .addQueryParameter("limit", "1")
                    .addQueryParameter("namespace", "0")
                    .addQueryParameter("format", "json")
                    .build()
                val title = Json.parseToJsonElement(getJson(search)).jsonArray.getOrNull(1)
                    ?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
                    ?: return@sending fail(R.string.wiki_nothing, query)
                val summary = "https://$host/api/rest_v1/page/summary".toHttpUrl().newBuilder()
                    .addPathSegment(title.replace(' ', '_'))
                    .build()
                val extract = parse(getJson(summary)).text("extract")
                    ?: return@sending fail(R.string.wiki_nothing, query)
                val short = extract.split(Regex("(?<=[.!?।])\\s+")).take(2).joinToString(" ")
                ToolResult(short, detail = context.getString(R.string.wiki_source, title))
            }
        } catch (e: HttpFailure) {
            fail(if (e.code == 429) R.string.rate_limited else R.string.service_down)
        } catch (_: IOException) {
            fail(R.string.service_down)
        } catch (_: SerializationException) {
            fail(R.string.service_down)
        } catch (_: IllegalArgumentException) {
            fail(R.string.service_down)
        }
    }
}
