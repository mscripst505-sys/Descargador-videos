package com.felipe.descargador

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/** Descarga la cola en segundo plano, con notificación de progreso */
class DescargaService : Service() {

    companion object {
        const val CANAL_PROGRESO = "progreso"
        const val CANAL_LISTO = "listo"
        const val ID_NOTIF = 1
        const val ACCION_CANCELAR = "cancelar"
        const val EXTRA_ID = "id"

        fun iniciar(ctx: Context) {
            val i = Intent(ctx, DescargaService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }

        /** Cancela todas las descargas pendientes y la que está en curso */
        fun cancelarTodas() {
            Cola.tareas.value.filter { it.activa }.forEach { cancelar(it.id) }
        }

        /** Cancela una tarea (en espera o descargando) */
        fun cancelar(id: String) {
            val t = Cola.buscar(id) ?: return
            if (!t.activa) return
            val estabaDescargando = t.estado == Estado.DESCARGANDO
            Cola.actualizar(id) { it.copy(estado = Estado.CANCELADO, mensaje = tr("Cancelada", "Cancelled")) }
            if (estabaDescargando) {
                Thread {
                    try { YoutubeDL.getInstance().destroyProcessById(id) } catch (e: Exception) { }
                }.start()
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var trabajando = false
    private var bloqueo: PowerManager.WakeLock? = null
    private var ultimaNotif = 0L
    private var avisoId = 100

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        crearCanales()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_CANCELAR) {
            intent.getStringExtra(EXTRA_ID)?.let { cancelar(it) }
        }
        val notif = notificacionProgreso(tr("Preparando descarga…", "Preparing download…"), 0, true, null)
        ServiceCompat.startForeground(
            this, ID_NOTIF, notif,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )
        val arrancar = synchronized(candado) {
            if (!trabajando) { trabajando = true; true } else false
        }
        if (arrancar) {
            mantenerDespierto(true)
            scope.launch { procesarCola() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        mantenerDespierto(false)
        scope.cancel()
        super.onDestroy()
    }

    private val candado = Any()

    private fun procesarCola() {
        while (true) {
            val t = synchronized(candado) {
                Cola.siguiente() ?: run { trabajando = false; null }
            } ?: break
            esperarWifi()
            if (Cola.buscar(t.id)?.estado != Estado.EN_ESPERA) continue
            descargar(t)
        }
        mantenerDespierto(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun descargar(t: Tarea) {
        Cola.actualizar(t.id) { it.copy(estado = Estado.DESCARGANDO, progreso = 0, mensaje = tr("Iniciando…", "Starting…")) }
        mostrarProgreso(t.titulo, 0, true, t.id, forzar = true)

        val carpeta = Archivos.carpetaPara(Formatos.esSoloAudio(t.args))
        carpeta.mkdirs()
        val antes = carpeta.listFiles()?.map { it.name }?.toSet() ?: emptySet()

        try {
            val request = YoutubeDLRequest(t.url).apply {
                addOption("-o", File(carpeta, "%(title).80s [%(id)s].%(ext)s").absolutePath)
                addOption("--no-mtime")
                addOption("--write-thumbnail")
                var i = 0
                val a = t.args
                while (i < a.size) {
                    if (i + 1 < a.size && !a[i + 1].startsWith("-")) {
                        addOption(a[i], a[i + 1]); i += 2
                    } else {
                        addOption(a[i]); i += 1
                    }
                }
            }
            YoutubeDL.getInstance().execute(request, t.id) { pct, eta, _ ->
                val p = if (pct >= 0) pct.toInt() else -1
                val msg = when {
                    p < 0 -> tr("Procesando…", "Processing…")
                    eta > 0 -> tr("$p% · faltan ${formatoTiempo(eta)}", "$p% · ${formatoTiempo(eta)} left")
                    else -> "$p%"
                }
                Cola.actualizar(t.id) {
                    if (it.estado == Estado.DESCARGANDO)
                        it.copy(progreso = if (p >= 0) p else it.progreso, mensaje = msg)
                    else it
                }
                mostrarProgreso(t.titulo, if (p >= 0) p else 0, p < 0, t.id)
            }
            val nuevos = guardarMiniaturas(carpeta, antes)
            // Si la cancelaste justo cuando terminaba, se respeta la cancelación
            if (Cola.buscar(t.id)?.estado == Estado.CANCELADO) {
                nuevos.forEach { File(it).delete() }
                return
            }
            MediaScannerConnection.scanFile(this, nuevos.toTypedArray(), null, null)
            // El título real sale del archivo descargado (útil en descargas por lote)
            val titulo = nuevos.map { File(it) }.firstOrNull { Archivos.esMedia(it) }
                ?.let { Archivos.nombreBonito(it) } ?: t.titulo
            Cola.actualizar(t.id) {
                if (it.estado == Estado.DESCARGANDO)
                    it.copy(estado = Estado.LISTO, progreso = 100, mensaje = tr("Descargado", "Downloaded"), titulo = titulo)
                else it
            }
            avisoTerminado(tr("Descarga lista", "Download complete"), titulo)
        } catch (e: Exception) {
            Archivos.limpiarTemporales()
            guardarMiniaturas(carpeta, antes)
            val actual = Cola.buscar(t.id)
            if (actual?.estado != Estado.CANCELADO) {
                val error = resumenError(e)
                Cola.actualizar(t.id) { it.copy(estado = Estado.ERROR, mensaje = error) }
                avisoTerminado(tr("Falló la descarga", "Download failed"), t.titulo)
            }
        }
    }

    /** Mueve las miniaturas nuevas a la carpeta privada de la app. Devuelve los archivos nuevos. */
    private fun guardarMiniaturas(carpeta: File, antes: Set<String>): List<String> {
        val dir = Archivos.carpetaMiniaturas(this)
        val nuevos = mutableListOf<String>()
        carpeta.listFiles()?.filter { it.isFile && it.name !in antes }?.forEach { f ->
            if (Archivos.esImagen(f)) {
                try {
                    f.copyTo(File(dir, f.name), overwrite = true)
                    f.delete()
                } catch (e: Exception) { }
            } else if (!Archivos.esTemporal(f)) {
                nuevos.add(f.absolutePath)
            }
        }
        return nuevos
    }

    // ---------- Notificaciones ----------

    private fun crearCanales() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CANAL_PROGRESO, tr("Progreso de descargas", "Download progress"), NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CANAL_LISTO, tr("Descargas terminadas", "Finished downloads"), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun abrirApp(historial: Boolean): PendingIntent =
        PendingIntent.getActivity(
            this, if (historial) 2 else 1,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SECCION, if (historial) "historial" else "inicio")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun notificacionProgreso(
        titulo: String, progreso: Int, indeterminado: Boolean, id: String?
    ): android.app.Notification {
        val pendientes = Cola.tareas.value.count { it.estado == Estado.EN_ESPERA }
        val b = NotificationCompat.Builder(this, CANAL_PROGRESO)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(titulo)
            .setContentText(
                (if (indeterminado) tr("Procesando…", "Processing…") else "$progreso%") +
                    (if (pendientes > 0) tr(" · $pendientes en espera", " · $pendientes waiting") else "")
            )
            .setProgress(100, progreso, indeterminado)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp(false))
        if (id != null) {
            val cancelar = PendingIntent.getService(
                this, id.hashCode(),
                Intent(this, DescargaService::class.java)
                    .setAction(ACCION_CANCELAR).putExtra(EXTRA_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel, tr("Cancelar", "Cancel"), cancelar)
        }
        return b.build()
    }

    private fun mostrarProgreso(titulo: String, p: Int, indet: Boolean, id: String, forzar: Boolean = false) {
        val ahora = System.currentTimeMillis()
        if (!forzar && ahora - ultimaNotif < 700) return
        ultimaNotif = ahora
        try {
            NotificationManagerCompat.from(this).notify(ID_NOTIF, notificacionProgreso(titulo, p, indet, id))
        } catch (e: SecurityException) { }
    }

    private fun avisoTerminado(encabezado: String, titulo: String) {
        val n = NotificationCompat.Builder(this, CANAL_LISTO)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(encabezado)
            .setContentText(titulo)
            .setAutoCancel(true)
            .setContentIntent(abrirApp(true))
            .build()
        try {
            NotificationManagerCompat.from(this).notify(avisoId++, n)
        } catch (e: SecurityException) { }
    }

    // ---------- Utilidades ----------

    private fun mantenerDespierto(si: Boolean) {
        if (si) {
            if (bloqueo == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                bloqueo = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Descargador:descarga")
                bloqueo?.acquire(12 * 60 * 60 * 1000L)
            }
        } else {
            try { if (bloqueo?.isHeld == true) bloqueo?.release() } catch (e: Exception) { }
            bloqueo = null
        }
    }

    /** Si el usuario eligió "solo con Wi-Fi", espera a que haya Wi-Fi */
    private fun esperarWifi() {
        val prefs = getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        var avisado = false
        while (prefs.getBoolean("soloWifi", false) && !hayWifi() && Cola.siguiente() != null) {
            if (!avisado) {
                avisado = true
                try {
                    NotificationManagerCompat.from(this).notify(
                        ID_NOTIF, notificacionProgreso(tr("Esperando Wi-Fi para descargar…", "Waiting for Wi-Fi to download…"), 0, true, null)
                    )
                } catch (e: SecurityException) { }
            }
            Thread.sleep(5000)
        }
    }

    private fun hayWifi(): Boolean = try {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps != null && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
    } catch (e: Exception) { true }

    private fun formatoTiempo(seg: Long): String =
        if (seg >= 60) "${seg / 60} min ${seg % 60} s" else "$seg s"
}

fun resumenError(e: Exception): String = Errores.amigable(e.message ?: e.toString())
