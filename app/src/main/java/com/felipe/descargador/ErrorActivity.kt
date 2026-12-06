package com.felipe.descargador

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Pantalla que aparece si NeonFox falla. Corre en un proceso aparte (":error")
 * y no usa temas ni librerías, para que funcione aunque la app esté rota.
 */
class ErrorActivity : Activity() {

    companion object {
        const val EXTRA_TRAZA = "traza"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Idioma.actualizar(this)
        val traza = intent.getStringExtra(EXTRA_TRAZA) ?: tr("Sin detalles", "No details")
        val d = resources.displayMetrics.density
        val p = (16 * d).toInt()

        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p, p * 2, p, p)
            setBackgroundColor(Color.parseColor("#121212"))
        }
        raiz.addView(TextView(this).apply {
            text = tr("😿 NeonFox tuvo un problema", "😿 NeonFox ran into a problem")
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        raiz.addView(TextView(this).apply {
            text = tr("La app se cerró por un error. Copia el detalle y envíalo para que se pueda corregir.", "The app closed because of an error. Copy the details and send them so it can be fixed.")
            textSize = 15f
            setTextColor(Color.parseColor("#CCCCCC"))
            setPadding(0, p / 2, 0, p)
        })

        val botones = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        botones.addView(Button(this).apply {
            text = tr("Copiar error", "Copy error")
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Error de NeonFox", traza))
                Toast.makeText(this@ErrorActivity, tr("Error copiado", "Error copied"), Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        botones.addView(Button(this).apply {
            text = tr("Reportar", "Report")
            setOnClickListener {
                val cuerpo = Uri.encode(tr("Describe qué estabas haciendo:\n\n\n```\n${traza.take(3000)}\n```", "Describe what you were doing:\n\n\n```\n${traza.take(3000)}\n```"))
                val url = "https://github.com/mscripst505-sys/Descargador-videos/issues/new?title=" +
                    Uri.encode(tr("La app se cierra", "The app crashes")) + "&body=" + cuerpo
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { }
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        botones.addView(Button(this).apply {
            text = tr("Reabrir", "Reopen")
            setOnClickListener {
                startActivity(Intent(this@ErrorActivity, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                finish()
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        raiz.addView(botones)

        val scroll = ScrollView(this)
        scroll.addView(TextView(this).apply {
            text = traza
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#FF8A80"))
            setTextIsSelectable(true)
            setPadding(0, p, 0, p)
            gravity = Gravity.START
        })
        raiz.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(raiz)
    }
}

/** Instala el "atrapa-errores": si algo truena, se muestra ErrorActivity con el detalle */
object AtrapaErrores {
    fun instalar(app: android.app.Application) {
        val previo = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, e ->
            try {
                val version = try {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                } catch (x: Exception) { "?" }
                val traza = "NeonFox $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
                    tr("${Build.MANUFACTURER} ${Build.MODEL}\nHilo: ${hilo.name}\n\n", "${Build.MANUFACTURER} ${Build.MODEL}\nThread: ${hilo.name}\n\n") +
                    android.util.Log.getStackTraceString(e)
                app.startActivity(
                    Intent(app, ErrorActivity::class.java)
                        .putExtra(ErrorActivity.EXTRA_TRAZA, traza)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            } catch (x: Throwable) {
                previo?.uncaughtException(hilo, e)
            }
        }
    }
}
