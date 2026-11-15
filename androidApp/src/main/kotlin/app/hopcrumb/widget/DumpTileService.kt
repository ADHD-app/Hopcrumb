package app.hopcrumb.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.hopcrumb.platform.LaunchTarget
import app.hopcrumb.platform.notifications.NotificationIntents

/**
 * The Brain dump Quick Settings tile (docs/plans/WIDGETS.md W4): one tap opens Brain dump with the keyboard up and
 * collapses the shade. No permission; the user adds it from the shade editor or the in-app offer (Android 13+).
 */
class DumpTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = NotificationIntents.openAppIntent(this, LaunchTarget.BrainDump, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
