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
import java.util.concurrent.ConcurrentHashMap

/**
 * Descarga la cola en segundo plano, con notificación de progreso.
 * Puede bajar varias a la vez (ajuste "descargas a la vez") y pausar/reanudar:
 * cada tarea se descarga en su propia carpeta oculta, donde yt-dlp continúa lo que ya tenía.
 */
class DescargaService : Service() {

    companion object {
        const val CANAL_PROGRESO = "progreso"
        const val CANAL_LISTO = "listo"
        const val ID_NOTIF = 1
        const val ACCION_CANCELAR = "cancelar"
        const val ACCION_PAUSAR = "pausar"
        const val EXTRA_ID = "id"

        fun iniciar(ctx: Context) {
            val i = Intent(ctx, DescargaService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }

        /** Cuántas descargas pueden ir al mismo tiempo (1 a 3) */
        fun simultaneas(ctx: Context): Int =
            ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getInt("simultaneas", 2).coerceIn(1, 3)

        /** Cancela todas las descargas pendientes, en pausa y en curso */
        fun cancelarTodas() {
            Cola.tareas.value.filter { it.activa }.forEach { cancelar(it.id) }
        }

        /** Cancela una tarea (en espera, en pausa o descargando) */
        fun cancelar(id: String) {
            val t = Cola.buscar(id) ?: return
            if (!t.activa) return
            val estabaDescargando = t.estado == Estado.DESCARGANDO
            Cola.actualizar(id) { it.copy(estado = Estado.CANCELADO, mensaje = tr("Cancelada", "Cancelled")) }
            if (estabaDescargando) detener(id)
            else Thread { Archivos.borrarTemporal(id) }.start()
        }

        /** Pausa una tarea; lo descargado se conserva para continuar después */
        fun pausar(id: String) {
            val t = Cola.buscar(id) ?: return
            val estabaDescargando = t.estado == Estado.DESCARGANDO
            Cola.pausar(id)
            if (estabaDescargando) detener(id)
        }

        fun reanudar(ctx: Context, id: String) {
            Cola.reanudar(id)
            iniciar(ctx)
        }

        private fun detener(id: String) {
            Thread {
                try { YoutubeDL.getInstance().destroyProcessById(id) } catch (e: Exception) { }
            }.start()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val candado = Any()
    private var trabajadores = 0
    private var ultimoInicio = 0
    private var bloqueo: PowerManager.WakeLock? = null
    @Volatile private var ultimaNotif = 0L
    private var avisoId = 100
    /** Tareas que están en una etapa sin porcentaje (uniendo audio y video, convirtiendo…) */
    private val sinPorcentaje = ConcurrentHashMap<String, Boolean>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        crearCanales()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACCION_CANCELAR -> intent.getStringExtra(EXTRA_ID)?.let { cancelar(it) }
            ACCION_PAUSAR -> intent.getStringExtra(EXTRA_ID)?.let { pausar(it) }
        }
        ServiceCompat.startForeground(
            this, ID_NOTIF, notificacion(tr("Preparando descarga…", "Preparing download…"), "", 0, true, null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )
        synchronized(candado) {
            ultimoInicio = startId
            val max = simultaneas(this)
            val pendientes = Cola.tareas.value.count { it.estado == Estado.EN_ESPERA }
            val nuevos = minOf(max - trabajadores, pendientes).coerceAtLeast(0)
            repeat(nuevos) {
                trabajadores++
                scope.launch { trabajar() }
            }
            if (trabajadores > 0) mantenerDespierto(true)
            else terminarSiNoHayNada()
        }
        refrescarNotificacion(forzar = true)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        mantenerDespierto(false)
        scope.cancel()
        super.onDestroy()
    }

    /** Cada trabajador toma tareas de la cola hasta que se acaban */
    private fun trabajar() {
        try {
            while (true) {
                esperarWifi()
                val t = Cola.tomarSiguiente() ?: break
                descargar(t)
                refrescarNotificacion(forzar = true)
            }
        } finally {
            synchronized(candado) {
                trabajadores--
                if (trabajadores == 0) terminarSiNoHayNada()
            }
        }
    }

    /** Llamar con el candado tomado */
    private fun terminarSiNoHayNada() {
        if (Cola.tareas.value.any { it.estado == Estado.EN_ESPERA }) {
            // Llegó algo nuevo justo ahora: sigue trabajando
            trabajadores++
            scope.launch { trabajar() }
            return
        }
        mantenerDespierto(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelfResult(ultimoInicio)
    }

    private fun descargar(t: Tarea) {
        refrescarNotificacion(forzar = true)
        val soloAudio = Formatos.esSoloAudio(t.args)
        val carpeta = Archivos.carpetaPara(soloAudio)
        val temporal = Archivos.carpetaTemporal(t.id, soloAudio)
        temporal.mkdirs()

        try {
            val request = YoutubeDLRequest(t.url).apply {
                addOption("-o", File(temporal, "%(title).80s [%(id)s].%(ext)s").absolutePath)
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
                sinPorcentaje[t.id] = p < 0
                Cola.actualizar(t.id) {
                    if (it.estado == Estado.DESCARGANDO)
                        it.copy(progreso = if (p >= 0) p else it.progreso, mensaje = msg)
                    else it
                }
                refrescarNotificacion()
            }
            // Si la cancelaste justo cuando terminaba, se respeta la cancelación
            if (Cola.buscar(t.id)?.estado == Estado.CANCELADO) {
                temporal.deleteRecursively()
                return
            }
            // Si se pausó y el proceso terminó sin error, solo se sigue si de verdad ya hay un archivo completo
            if (Cola.buscar(t.id)?.estado == Estado.PAUSADO &&
                temporal.listFiles()?.none { Archivos.esMedia(it) && !Archivos.esTemporal(it) } != false) {
                return
            }
            val nuevos = sacarArchivos(temporal, carpeta)
            MediaScannerConnection.scanFile(this, nuevos.toTypedArray(), null, null)
            // El título real sale del archivo descargado (útil en descargas por lote)
            val titulo = nuevos.map { File(it) }.firstOrNull { Archivos.esMedia(it) }
                ?.let { Archivos.nombreBonito(it) } ?: t.titulo
            Cola.actualizar(t.id) {
                if (it.estado == Estado.DESCARGANDO || it.estado == Estado.PAUSADO)
                    it.copy(estado = Estado.LISTO, progreso = 100, mensaje = tr("Descargado", "Downloaded"), titulo = titulo)
                else it
            }
            avisoTerminado(tr("Descarga lista", "Download complete"), titulo)
        } catch (e: Exception) {
            when (Cola.buscar(t.id)?.estado) {
                // En pausa: se deja la carpeta para continuar después
                Estado.PAUSADO -> Cola.actualizar(t.id) { it.copy(mensaje = "") }
                Estado.CANCELADO -> temporal.deleteRecursively()
                else -> {
                    // Se conserva lo descargado: "Reintentar" continúa donde se quedó
                    val error = resumenError(e)
                    Cola.actualizar(t.id) { it.copy(estado = Estado.ERROR, mensaje = error) }
                    avisoTerminado(tr("Falló la descarga", "Download failed"), t.titulo)
                }
            }
        } finally {
            sinPorcentaje.remove(t.id)
        }
    }

    /**
     * Pasa lo descargado de la carpeta temporal a la carpeta final.
     * Las miniaturas van a la memoria privada de la app. Devuelve los archivos finales.
     */
    private fun sacarArchivos(temporal: File, destino: File): List<String> {
        destino.mkdirs()
        val miniaturas = Archivos.carpetaMiniaturas(this)
        val nuevos = mutableListOf<String>()
        temporal.listFiles()?.filter { it.isFile }?.forEach { f ->
            try {
                when {
                    Archivos.esImagen(f) -> { f.copyTo(File(miniaturas, f.name), overwrite = true); f.delete() }
                    Archivos.esTemporal(f) -> f.delete()
                    else -> {
                        val final = File(destino, f.name)
                        if (final.exists()) final.delete()
                        if (!f.renameTo(final)) { f.copyTo(final, overwrite = true); f.delete() }
                        nuevos.add(final.absolutePath)
                    }
                }
            } catch (e: Exception) { }
        }
        temporal.deleteRecursively()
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

    private fun accion(accion: String, id: String): PendingIntent =
        PendingIntent.getService(
            this, (accion + id).hashCode(),
            Intent(this, DescargaService::class.java).setAction(accion).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun notificacion(
        titulo: String, texto: String, progreso: Int, indeterminado: Boolean, id: String?
    ): android.app.Notification {
        val b = NotificationCompat.Builder(this, CANAL_PROGRESO)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setProgress(100, progreso, indeterminado)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp(false))
        if (id != null) {
            b.addAction(android.R.drawable.ic_media_pause, tr("Pausar", "Pause"), accion(ACCION_PAUSAR, id))
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel, tr("Cancelar", "Cancel"), accion(ACCION_CANCELAR, id))
        }
        return b.build()
    }

    /** Una sola notificación que resume todo lo que se está descargando */
    private fun refrescarNotificacion(forzar: Boolean = false) {
        val ahora = System.currentTimeMillis()
        if (!forzar && ahora - ultimaNotif < 700) return
        ultimaNotif = ahora
        val lista = Cola.tareas.value
        val bajando = lista.filter { it.estado == Estado.DESCARGANDO }
        if (bajando.isEmpty()) return
        val espera = lista.count { it.estado == Estado.EN_ESPERA }
        val extra = if (espera > 0) tr(" · $espera en espera", " · $espera waiting") else ""
        val n = if (bajando.size == 1) {
            val t = bajando[0]
            val indet = sinPorcentaje[t.id] == true || t.progreso <= 0
            notificacion(t.titulo, (if (indet) tr("Procesando…", "Processing…") else "${t.progreso}%") + extra,
                t.progreso, indet, t.id)
        } else {
            val promedio = bajando.sumOf { it.progreso } / bajando.size
            notificacion(tr("Descargando ${bajando.size} archivos", "Downloading ${bajando.size} files"),
                "$promedio%$extra", promedio, false, null)
        }
        try { NotificationManagerCompat.from(this).notify(ID_NOTIF, n) } catch (e: SecurityException) { }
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
            synchronized(candado) { NotificationManagerCompat.from(this).notify(avisoId++, n) }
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
                        ID_NOTIF, notificacion(tr("Esperando Wi-Fi para descargar…", "Waiting for Wi-Fi to download…"), "", 0, true, null)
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
