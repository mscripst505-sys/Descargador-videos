package com.felipe.descargador

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

class App : Application() {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // En el proceso de la pantalla de errores no se inicia nada más
        if (esProcesoDeError()) return
        AtrapaErrores.instalar(this)
        Tema.aplicarModo(this)
        Idioma.aplicar(this)
        // La cola se guarda en el teléfono y se recupera si Android cerró la app
        ColaGuardado.restaurar(this)
        alcance.launch {
            Cola.tareas.sample(1500).collect { ColaGuardado.guardar(this@App, it) }
        }
        try {
            YoutubeDL.getInstance().init(this)
            FFmpeg.getInstance().init(this)
        } catch (e: Exception) {
            Log.e("Descargador", "No se pudo iniciar el motor", e)
        }
    }

    private fun esProcesoDeError(): Boolean = try {
        val nombre = if (android.os.Build.VERSION.SDK_INT >= 28) android.app.Application.getProcessName()
        else java.io.File("/proc/self/cmdline").readText().trim { it <= ' ' || it == '\u0000' }
        nombre.endsWith(":error")
    } catch (e: Exception) { false }
}
