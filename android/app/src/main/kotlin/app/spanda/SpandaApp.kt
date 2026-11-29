package app.spanda

import android.app.Application
import app.spanda.character.CharacterHub
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SpandaApp : Application() {
    @Inject lateinit var hub: CharacterHub

    override fun onCreate() {
        super.onCreate()
        hub.start()
    }
}
