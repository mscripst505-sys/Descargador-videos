package com.felipe.descargador

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ventanas de "Nueva versión disponible" → descarga → instalación */
class AvisoActualizacion(private val act: AppCompatActivity) {

    private val prefs = act.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private var esperandoPermiso: VersionNueva? = null
    private var buscando = false

    private fun versionLocal(): String = try {
        act.packageManager.getPackageInfo(act.packageName, 0).versionName ?: "0"
    } catch (e: Exception) { "0" }

    /**
     * Revisa si hay una versión nueva.
     * manual = true cuando la persona toca "Buscar actualizaciones": siempre responde algo.
     */
    fun revisar(manual: Boolean) {
        if (buscando) return
        val ahora = System.currentTimeMillis()
        if (!manual && ahora - prefs.getLong("ultimaRevisionApp", 0L) < 3L * 60 * 60 * 1000) return
        buscando = true
        if (manual) Toast.makeText(act, tr("Buscando actualizaciones…", "Checking for updates…"), Toast.LENGTH_SHORT).show()
        act.lifecycleScope.launch {
            val v = withContext(Dispatchers.IO) { Actualizador.buscar() }
            buscando = false
            if (act.isFinishing || act.isDestroyed) return@launch
            if (v == null) {
                if (manual) Toast.makeText(act, tr("No pude revisar. ¿Tienes internet?", "Couldn't check. Are you online?"), Toast.LENGTH_SHORT).show()
                return@launch
            }
            prefs.edit().putLong("ultimaRevisionApp", ahora).apply()
            if (!Actualizador.esMasNueva(v.nombre, versionLocal())) {
                if (manual) Toast.makeText(act, tr("Ya tienes la versión más nueva (${versionLocal()}).", "You already have the latest version (${versionLocal()})."), Toast.LENGTH_SHORT).show()
                return@launch
            }
            // tr("Ahora no", "Not now") pospone esa misma versión un día
            val omitida = prefs.getString("versionOmitida", "") == v.nombre &&
                ahora - prefs.getLong("versionOmitidaCuando", 0L) < 24L * 60 * 60 * 1000
            if (!manual && omitida) return@launch
            mostrarNovedad(v)
        }
    }

    private fun mostrarNovedad(v: VersionNueva) {
        val mb = if (v.bytes > 0) " · ${v.bytes / 1_048_576} MB" else ""
        val notas = Actualizador.limpiarNotas(Actualizador.notasEnIdioma(v.notas, Idioma.ingles))
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("¡NeonFox ${v.nombre} ya está aquí!", "NeonFox ${v.nombre} is here!"))
            .setMessage(tr("Tienes la ${versionLocal()}$mb\n\n$notas", "You have ${versionLocal()}$mb\n\n$notas"))
            .setPositiveButton(tr("Actualizar", "Update")) { _, _ -> empezar(v) }
            .setNegativeButton(tr("Ahora no", "Not now")) { _, _ ->
                prefs.edit()
                    .putString("versionOmitida", v.nombre)
                    .putLong("versionOmitidaCuando", System.currentTimeMillis())
                    .apply()
            }
            .show()
    }

    private fun puedeInstalar() =
        Build.VERSION.SDK_INT < 26 || act.packageManager.canRequestPackageInstalls()

    private fun empezar(v: VersionNueva) {
        if (puedeInstalar()) { descargar(v); return }
        // Solo la primera vez: Android pide permitir que NeonFox instale actualizaciones
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Un permiso, solo una vez", "One permission, just once"))
            .setMessage(tr("Para que NeonFox pueda instalar sus propias actualizaciones, activa \"Permitir de esta fuente\" en la siguiente pantalla y regresa.", "So NeonFox can install its own updates, turn on \"Allow from this source\" on the next screen and come back."))
            .setPositiveButton(tr("Ir al permiso", "Go to permission")) { _, _ ->
                esperandoPermiso = v
                try {
                    act.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${act.packageName}"))
                    )
                } catch (e: Exception) {
                    esperandoPermiso = null
                    Toast.makeText(act, tr("No pude abrir los ajustes.", "Couldn't open settings."), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    /** Llamar desde onResume: si la persona regresó de dar el permiso, seguimos solos */
    fun alVolver() {
        val v = esperandoPermiso ?: return
        esperandoPermiso = null
        if (puedeInstalar()) descargar(v)
        else Toast.makeText(act, tr("Sin ese permiso no puedo instalar la actualización.", "Without that permission I can't install the update."), Toast.LENGTH_LONG).show()
    }

    private fun descargar(v: VersionNueva) {
        val densidad = act.resources.displayMetrics.density
        val barra = LinearProgressIndicator(act).apply { max = 100; isIndeterminate = true }
        val texto = TextView(act).apply { text = tr("Descargando…", "Downloading…"); alpha = 0.8f }
        val caja = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            val p = (24 * densidad).toInt()
            setPadding(p, (8 * densidad).toInt(), p, 0)
            addView(texto)
            addView(barra, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (12 * densidad).toInt() })
        }
        var cancelado = false
        val dialogo: AlertDialog = MaterialAlertDialogBuilder(act)
            .setTitle(tr("Actualizando a ${v.nombre}", "Updating to ${v.nombre}"))
            .setView(caja)
            .setCancelable(false)
            .setNegativeButton(tr("Cancelar", "Cancel")) { _, _ -> cancelado = true }
            .show()

        act.lifecycleScope.launch {
            val apk = withContext(Dispatchers.IO) {
                Actualizador.descargar(act, v, { cancelado }) { p ->
                    act.runOnUiThread {
                        barra.isIndeterminate = false
                        barra.setProgressCompat(p, true)
                        texto.text = tr("Descargando… $p%", "Downloading… $p%")
                    }
                }
            }
            if (cancelado) return@launch
            if (apk == null) {
                dialogo.dismiss()
                Toast.makeText(act, tr("La descarga falló. Revisa tu internet e inténtalo de nuevo.", "The download failed. Check your connection and try again."), Toast.LENGTH_LONG).show()
                return@launch
            }
            texto.text = tr("Instalando… NeonFox se cerrará y te avisará cuando esté lista.", "Installing… NeonFox will close and let you know when it's ready.")
            barra.isIndeterminate = true
            try {
                withContext(Dispatchers.IO) { Actualizador.instalar(act, apk) }
            } catch (e: Exception) {
                dialogo.dismiss()
                Toast.makeText(act, tr("No se pudo iniciar la instalación.", "Couldn't start the installation."), Toast.LENGTH_LONG).show()
            }
        }
    }
}
