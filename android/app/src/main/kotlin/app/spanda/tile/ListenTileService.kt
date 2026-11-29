package app.spanda.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.spanda.assistant.AppVisibility
import app.spanda.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Quick Settings button "Talk to Spanda". Only the system can bind to it. */
@AndroidEntryPoint
class ListenTileService : TileService() {
    @Inject lateinit var visibility: AppVisibility

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        // A flag inside our own process, so no other app can ask us to start listening.
        visibility.listenRequested.value = true
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
