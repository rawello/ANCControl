package com.rawello.anccontrol

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class ANCService : TileService() {

    override fun onClick() {
        super.onClick()
        if (!AncController.hasPermissions(this)) {
            showPermissionNotification()
            return
        }
        val mode = AncController.nextMode(this)
        renderTile(mode, sent = true)
        AncController.setMode(this, mode) { success ->
            renderTile(mode, sent = success)
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        renderTile(AncController.getMode(this), sent = true)
    }

    private fun renderTile(mode: AncController.Mode, sent: Boolean) {
        val tile = qsTile ?: return
        tile.label = "ANC"
        tile.state = if (mode == AncController.Mode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.contentDescription = "Режим наушников: ${mode.label}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = mode.label
        }
        if (sent) {
            tile.updateTile()
        }
    }

    private fun showPermissionNotification() {
        val channelId = "anc_control_channel"
        val notificationId = 1

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_anc_icon)
            .setContentTitle("Permissions")
            .setContentText("Grant permissions for normal work")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(this).notify(notificationId, notification)
    }
}
