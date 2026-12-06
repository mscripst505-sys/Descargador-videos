package com.felipe.descargador

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Botón de NeonFox en el panel rápido de Android (donde están el Wi-Fi y la linterna).
 * Al tocarlo, descarga el enlace que copiaste: aparece la hoja de "Video / Solo audio".
 */
class TileDescarga : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "NeonFox"
            if (Build.VERSION.SDK_INT >= 29) subtitle = tr("Descargar lo copiado", "Download copied link")
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, CompartirActivity::class.java)
            .setAction(CompartirActivity.ACCION_PORTAPAPELES)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
