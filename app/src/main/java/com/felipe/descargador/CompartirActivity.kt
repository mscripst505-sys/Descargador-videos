package com.felipe.descargador

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Se abre cuando compartes un enlace con NeonFox desde otra app (TikTok, Instagram…).
 * Muestra una hoja a media pantalla, encima de esa app, para elegir "Video" o "Solo audio".
 * La descarga se agrega a la cola y sigue en segundo plano; tú te quedas donde estabas.
 */
class CompartirActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("ajustes", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Idioma.actualizar(this)
        Tema.aplicarColor(this)

        val texto = intent?.getStringExtra(Intent.EXTRA_TEXT)
        val urls = Enlaces.extraer(texto)
        when {
            urls.isEmpty() -> {
                Toast.makeText(this, tr("No encontré ningún enlace para descargar.", "I didn't find any link to download."), Toast.LENGTH_SHORT).show()
                finish()
            }
            // Listas y varios enlaces tienen sus propias ventanas dentro de la app
            urls.size > 1 || Enlaces.esLista(urls[0]) -> abrirEnNeonFox(texto)
            else -> mostrarHoja(urls[0], texto)
        }
    }

    private fun mostrarHoja(url: String, texto: String?) {
        val hoja = BottomSheetDialog(this)
        val vista = layoutInflater.inflate(R.layout.hoja_compartir, null)
        hoja.setContentView(vista)
        hoja.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        hoja.behavior.skipCollapsed = true

        vista.findViewById<TextView>(R.id.hojaEnlace).text = Enlaces.corto(url)
        val fav = prefs.getString("calidad", "mejor") ?: "mejor"
        val claveVideo = if (fav == "audio") "mejor" else fav
        vista.findViewById<TextView>(R.id.hojaVideoCalidad).text = nombreCalidad(claveVideo)

        vista.findViewById<android.view.View>(R.id.hojaVideo).setOnClickListener {
            agregar(url, claveVideo); hoja.dismiss()
        }
        vista.findViewById<android.view.View>(R.id.hojaAudio).setOnClickListener {
            agregar(url, "audio"); hoja.dismiss()
        }
        vista.findViewById<android.view.View>(R.id.hojaMas).setOnClickListener {
            hoja.setOnDismissListener(null)
            hoja.dismiss()
            abrirEnNeonFox(texto)
        }
        hoja.setOnDismissListener { finish() }
        hoja.show()
    }

    private fun agregar(url: String, clave: String) {
        val args = Formatos.deClave(clave, prefs.getBoolean("subtitulos", true), prefs.getBoolean("patrocinios", false))
        Cola.agregar(Tarea(id = Cola.nuevoId(), url = url, titulo = Enlaces.corto(url), args = args))
        DescargaService.iniciar(this)
        val tipo = if (clave == "audio") tr("El audio", "The audio") else tr("El video", "The video")
        Toast.makeText(this, tr("$tipo se está descargando con NeonFox", "$tipo is downloading with NeonFox"), Toast.LENGTH_SHORT).show()
    }

    /** Pasa el enlace a la pantalla principal para elegir calidad, lista completa, etc. */
    private fun abrirEnNeonFox(texto: String?) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, texto)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        finish()
    }

    private fun nombreCalidad(clave: String) = when {
        clave.startsWith("h") -> tr("Calidad ${clave.drop(1)}p", "${clave.drop(1)}p quality")
        else -> tr("La mejor calidad disponible", "The best quality available")
    }
}
