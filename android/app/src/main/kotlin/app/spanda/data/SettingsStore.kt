package app.spanda.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.spanda.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class Settings(
    val character: String = PANDA,
    val pandaName: String = "Panda",
    val spiderName: String = "Spider",
    val pandaSkin: String = "classic",
    val spiderSkin: String = "neon",
    val sizeDp: Int = 72,
    val opacity: Float = 1f,
    val fadeWhenIdle: Boolean = true,
    val speakReplies: Boolean = true,
    val speechRate: Float = 1f,
    val speechPitch: Float = 1f,
    /** BCP-47 tag, or blank for the phone's language. */
    val voiceLanguage: String = "",
    /** Lets Spanda itself call weather and Wikipedia services. Off until the user turns it on. */
    val onlineFeatures: Boolean = false,
    /** Lets the phone's speech service send audio online. Off until the user turns it on. */
    val onlineSpeech: Boolean = false,
    val treatNetworkAsOnline: Boolean = false,
    val weatherCity: String = "",
    val countryCode: String = "",
    val theme: String = "system",
    val dynamicColor: Boolean = false,
    val floatingEnabled: Boolean = false,
    val overlayX: Int = -1,
    val overlayY: Int = -1,
    val lastWeather: String = "",
) {
    val name: String get() = if (character == SPIDER) spiderName else pandaName
    val skin: String get() = if (character == SPIDER) spiderSkin else pandaSkin

    companion object {
        const val PANDA = "panda"
        const val SPIDER = "spider"
        const val MIN_SIZE = 40
        const val MAX_SIZE = 140
    }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @AppScope scope: CoroutineScope,
) {
    private val flow: Flow<Settings> = context.dataStore.data.map(::read)

    val state: StateFlow<Settings> = flow.stateIn(scope, SharingStarted.Eagerly, Settings())

    /** The saved value, even right after process start. */
    suspend fun current(): Settings = flow.first()

    suspend fun update(change: (Settings) -> Settings) {
        context.dataStore.edit { prefs -> write(prefs, change(read(prefs))) }
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }

    private object Keys {
        val character = stringPreferencesKey("character")
        val pandaName = stringPreferencesKey("panda_name")
        val spiderName = stringPreferencesKey("spider_name")
        val pandaSkin = stringPreferencesKey("panda_skin")
        val spiderSkin = stringPreferencesKey("spider_skin")
        val sizeDp = intPreferencesKey("size_dp")
        val opacity = floatPreferencesKey("opacity")
        val fadeWhenIdle = booleanPreferencesKey("fade_idle")
        val speakReplies = booleanPreferencesKey("speak_replies")
        val speechRate = floatPreferencesKey("speech_rate")
        val speechPitch = floatPreferencesKey("speech_pitch")
        val voiceLanguage = stringPreferencesKey("voice_language")
        val onlineFeatures = booleanPreferencesKey("online_features")
        val onlineSpeech = booleanPreferencesKey("online_speech")
        val treatAsOnline = booleanPreferencesKey("treat_as_online")
        val weatherCity = stringPreferencesKey("weather_city")
        val countryCode = stringPreferencesKey("country_code")
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val floating = booleanPreferencesKey("floating")
        val overlayX = intPreferencesKey("overlay_x")
        val overlayY = intPreferencesKey("overlay_y")
        val lastWeather = stringPreferencesKey("last_weather")
    }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            character = p[Keys.character] ?: d.character,
            pandaName = p[Keys.pandaName] ?: d.pandaName,
            spiderName = p[Keys.spiderName] ?: d.spiderName,
            pandaSkin = p[Keys.pandaSkin] ?: d.pandaSkin,
            spiderSkin = p[Keys.spiderSkin] ?: d.spiderSkin,
            sizeDp = (p[Keys.sizeDp] ?: d.sizeDp).coerceIn(Settings.MIN_SIZE, Settings.MAX_SIZE),
            opacity = (p[Keys.opacity] ?: d.opacity).coerceIn(0.3f, 1f),
            fadeWhenIdle = p[Keys.fadeWhenIdle] ?: d.fadeWhenIdle,
            speakReplies = p[Keys.speakReplies] ?: d.speakReplies,
            speechRate = p[Keys.speechRate] ?: d.speechRate,
            speechPitch = p[Keys.speechPitch] ?: d.speechPitch,
            voiceLanguage = p[Keys.voiceLanguage] ?: d.voiceLanguage,
            onlineFeatures = p[Keys.onlineFeatures] ?: d.onlineFeatures,
            onlineSpeech = p[Keys.onlineSpeech] ?: d.onlineSpeech,
            treatNetworkAsOnline = p[Keys.treatAsOnline] ?: d.treatNetworkAsOnline,
            weatherCity = p[Keys.weatherCity] ?: d.weatherCity,
            countryCode = p[Keys.countryCode] ?: d.countryCode,
            theme = p[Keys.theme] ?: d.theme,
            dynamicColor = p[Keys.dynamicColor] ?: d.dynamicColor,
            floatingEnabled = p[Keys.floating] ?: d.floatingEnabled,
            overlayX = p[Keys.overlayX] ?: d.overlayX,
            overlayY = p[Keys.overlayY] ?: d.overlayY,
            lastWeather = p[Keys.lastWeather] ?: d.lastWeather,
        )
    }

    private fun write(p: MutablePreferences, s: Settings) {
        p[Keys.character] = s.character
        p[Keys.pandaName] = s.pandaName
        p[Keys.spiderName] = s.spiderName
        p[Keys.pandaSkin] = s.pandaSkin
        p[Keys.spiderSkin] = s.spiderSkin
        p[Keys.sizeDp] = s.sizeDp
        p[Keys.opacity] = s.opacity
        p[Keys.fadeWhenIdle] = s.fadeWhenIdle
        p[Keys.speakReplies] = s.speakReplies
        p[Keys.speechRate] = s.speechRate
        p[Keys.speechPitch] = s.speechPitch
        p[Keys.voiceLanguage] = s.voiceLanguage
        p[Keys.onlineFeatures] = s.onlineFeatures
        p[Keys.onlineSpeech] = s.onlineSpeech
        p[Keys.treatAsOnline] = s.treatNetworkAsOnline
        p[Keys.weatherCity] = s.weatherCity
        p[Keys.countryCode] = s.countryCode
        p[Keys.theme] = s.theme
        p[Keys.dynamicColor] = s.dynamicColor
        p[Keys.floating] = s.floatingEnabled
        p[Keys.overlayX] = s.overlayX
        p[Keys.overlayY] = s.overlayY
        p[Keys.lastWeather] = s.lastWeather
    }
}
