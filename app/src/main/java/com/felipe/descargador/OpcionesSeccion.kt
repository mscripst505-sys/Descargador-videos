package com.felipe.descargador

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Date

/** Pestaña "Opciones": apariencia, descargas, efectos y acerca de */
class OpcionesSeccion(
    private val act: AppCompatActivity,
    raiz: View,
    private val alBuscarVersion: () -> Unit = {},
    private val alActualizarMotor: () -> Unit
) {
    private val prefs = act.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val grupoModo: MaterialButtonToggleGroup = raiz.findViewById(R.id.grupoModo)
    private val switchFondo: MaterialSwitch = raiz.findViewById(R.id.switchFondo)
    private val paleta: GridLayout = raiz.findViewById(R.id.paleta)
    private val nombreColor: TextView = raiz.findViewById(R.id.nombreColor)
    private val puntoColor: View = raiz.findViewById(R.id.puntoColor)
    private val flechaColor: View = raiz.findViewById(R.id.flechaColor)
    private val infoMotor: TextView = raiz.findViewById(R.id.infoMotor)
    private val version: TextView = raiz.findViewById(R.id.version)
    private val calidadActual: TextView = raiz.findViewById(R.id.calidadActual)

    // Ojo: las listas deben declararse ANTES del bloque init, porque init las usa
    private val limites = listOf(0L to tr("Nunca avisar", "Never warn"), 100L to "100 MB", 250L to "250 MB",
        500L to "500 MB", 1024L to "1 GB", 2048L to "2 GB")

    private val calidades = listOf(
        "mejor" to tr("Mejor disponible", "Best available"),
        "h2160" to "4K (2160p)",
        "h1080" to "1080p",
        "h720" to "720p",
        "h480" to "480p",
        "h360" to "360p",
        "audio" to tr("Solo audio (MP3)", "Audio only (MP3)")
    )

    init {
        // ---- Apariencia ----
        grupoModo.check(
            when (Tema.modo(act)) {
                "claro" -> R.id.modoClaro
                "oscuro" -> R.id.modoOscuro
                else -> R.id.modoSistema
            }
        )
        grupoModo.addOnButtonCheckedListener { _, id, marcado ->
            if (!marcado) return@addOnButtonCheckedListener
            val nuevo = when (id) {
                R.id.modoClaro -> "claro"
                R.id.modoOscuro -> "oscuro"
                else -> "sistema"
            }
            if (nuevo != Tema.modo(act)) Tema.guardarModo(act, nuevo)
        }
        if (Tema.fondoDisponible()) {
            switchFondo.isChecked = Tema.usaFondo(act)
            switchFondo.setOnCheckedChangeListener { _, si ->
                Tema.guardarFondo(act, si)
                act.recreate()
            }
        } else {
            raiz.findViewById<View>(R.id.filaFondo).visibility = View.GONE
        }
        construirPaleta()
        // La paleta se despliega y se recoge al tocar "Color de la app"
        raiz.findViewById<View>(R.id.filaColor).setOnClickListener {
            val abrir = paleta.visibility != View.VISIBLE
            android.transition.TransitionManager.beginDelayedTransition(raiz as android.view.ViewGroup)
            paleta.visibility = if (abrir) View.VISIBLE else View.GONE
            flechaColor.animate()
                .rotation(if (abrir) 270f else 90f).setDuration(200).start()
        }

        // ---- Descargas ----
        mostrarCalidad()
        raiz.findViewById<View>(R.id.filaCalidad).setOnClickListener { elegirCalidad() }
        mostrarFormatoAudio(raiz)
        raiz.findViewById<View>(R.id.filaFormatoAudio).setOnClickListener { elegirFormatoAudio(raiz) }
        refrescarIdioma(raiz)
        raiz.findViewById<View>(R.id.filaIdioma).setOnClickListener { elegirIdioma() }
        enlazarInterruptor(raiz, R.id.filaPortapapeles, R.id.switchPortapapeles, "portapapeles")
        enlazarInterruptor(raiz, R.id.filaWifi, R.id.switchWifi, "soloWifi", porDefecto = false)
        enlazarInterruptor(raiz, R.id.filaSubtitulos, R.id.switchSubtitulos, "subtitulos")
        enlazarInterruptor(raiz, R.id.filaPatrocinios, R.id.switchPatrocinios, "patrocinios", porDefecto = false)
        mostrarLimite()
        raiz.findViewById<View>(R.id.filaLimite).setOnClickListener { elegirLimite() }
        raiz.findViewById<TextView>(R.id.simultaneasActual).text = DescargaService.simultaneas(act).toString()
        raiz.findViewById<View>(R.id.filaSimultaneas).setOnClickListener { elegirSimultaneas(raiz) }

        // ---- Efectos ----
        enlazarInterruptor(raiz, R.id.filaEfectos, R.id.switchEfectos, "efectos") { Efectos.activo = it }
        enlazarInterruptor(raiz, R.id.filaBienvenida, R.id.switchBienvenida, "bienvenida")
        enlazarInterruptor(raiz, R.id.filaParticulas, R.id.switchParticulas, "particulas")

        // ---- Acerca de ----
        raiz.findViewById<MaterialButton>(R.id.btnActualizarAhora).setOnClickListener { alActualizarMotor() }
        raiz.findViewById<View>(R.id.filaAviso).setOnClickListener {
            MaterialAlertDialogBuilder(act)
                .setTitle(tr("Aviso de uso", "Usage notice"))
                .setMessage(R.string.aviso_uso)
                .setPositiveButton(tr("Entendido", "Got it"), null)
                .show()
        }
        raiz.findViewById<View>(R.id.filaLicencia).setOnClickListener {
            MaterialAlertDialogBuilder(act)
                .setTitle(tr("Licencia GPL-3.0", "GPL-3.0 license"))
                .setMessage(
                    tr("NeonFox es software libre. Puedes usarlo, estudiarlo, modificarlo y compartirlo. " +
                        "Si distribuyes una versión modificada, debe publicarse también con licencia GPL-3.0 " +
                        "y con su código disponible.\n\nNeonFox se ofrece sin garantía de ningún tipo.",
                        "NeonFox is free software. You can use, study, modify and share it. " +
                        "If you distribute a modified version, it must also be released under GPL-3.0 " +
                        "with its source code available.\n\nNeonFox comes with no warranty of any kind.")
                )
                .setNeutralButton(tr("Ver texto completo", "Read full text")) { _, _ ->
                    try {
                        act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.gnu.org/licenses/gpl-3.0.html")))
                    } catch (e: Exception) { }
                }
                .setPositiveButton(tr("Cerrar", "Close"), null)
                .show()
        }
        val repo = "https://github.com/mscripst505-sys/Descargador-videos"
        raiz.findViewById<View>(R.id.filaPrivacidad).setOnClickListener {
            MaterialAlertDialogBuilder(act)
                .setTitle(tr("Política de privacidad", "Privacy policy"))
                .setMessage(
                    tr("NeonFox no recopila ningún dato: no tiene cuentas, anuncios, rastreadores ni estadísticas.\n\n" +
                        "Tus descargas, miniaturas y ajustes se guardan solo en tu teléfono.\n\n" +
                        "NeonFox solo se conecta a internet para descargar lo que tú pides, buscar actualizaciones " +
                        "en GitHub y mostrar los íconos de los sitios de Inicio.",
                        "NeonFox collects no data at all: no accounts, ads, trackers or analytics.\n\n" +
                        "Your downloads, thumbnails and settings are stored only on your phone.\n\n" +
                        "NeonFox only goes online to download what you ask for, check for updates " +
                        "on GitHub and show the icons of the sites on Home.")
                )
                .setNeutralButton(tr("Leer completa", "Read it all")) { _, _ -> abrirEnlace("$repo/blob/main/PRIVACIDAD.md") }
                .setPositiveButton(tr("Cerrar", "Close"), null)
                .show()
        }
        raiz.findViewById<View>(R.id.filaCreditos).setOnClickListener {
            MaterialAlertDialogBuilder(act)
                .setTitle(tr("Créditos", "Credits"))
                .setMessage(
                    tr("NeonFox fue creado por Felipe.\n\n" +
                        "Hecho con software libre:\n" +
                        "• yt-dlp: motor de descarga\n" +
                        "• youtubedl-android: yt-dlp en Android\n" +
                        "• FFmpeg: unión y conversión de audio y video\n" +
                        "• AndroidX Media3: reproductor\n" +
                        "• Material Components: diseño\n\n" +
                        "Gracias a todas las personas que mantienen estos proyectos.",
                        "NeonFox was created by Felipe.\n\n" +
                        "Built with free software:\n" +
                        "• yt-dlp: download engine\n" +
                        "• youtubedl-android: yt-dlp on Android\n" +
                        "• FFmpeg: merging and converting audio and video\n" +
                        "• AndroidX Media3: player\n" +
                        "• Material Components: design\n\n" +
                        "Thanks to everyone who maintains these projects.")
                )
                .setPositiveButton(tr("Cerrar", "Close"), null)
                .show()
        }
        raiz.findViewById<View>(R.id.filaCodigo).setOnClickListener { abrirEnlace(repo) }
        raiz.findViewById<View>(R.id.filaVersion).setOnClickListener { alBuscarVersion() }
        raiz.findViewById<View>(R.id.filaReportar).setOnClickListener { abrirEnlace("$repo/issues/new") }

        refrescarMotor()
        Efectos.aplicarATodo(raiz)
    }

    private fun enlazarInterruptor(
        raiz: View, filaId: Int, switchId: Int, clave: String,
        porDefecto: Boolean = true, alCambiar: (Boolean) -> Unit = {}
    ) {
        val sw = raiz.findViewById<MaterialSwitch>(switchId)
        sw.isChecked = prefs.getBoolean(clave, porDefecto)
        sw.setOnCheckedChangeListener { _, si ->
            prefs.edit().putBoolean(clave, si).apply()
            alCambiar(si)
        }
        val fila = raiz.findViewById<View>(filaId)
        fila.setOnClickListener { sw.toggle() }
        // TalkBack: el interruptor se anuncia con el nombre de su fila
        primerTexto(fila)?.let { sw.contentDescription = it }
    }

    private fun primerTexto(v: View): CharSequence? = when (v) {
        is TextView -> v.text?.takeIf { it.isNotBlank() }
        is android.view.ViewGroup -> (0 until v.childCount).asSequence()
            .filter { v.getChildAt(it) !is MaterialSwitch }
            .mapNotNull { primerTexto(v.getChildAt(it)) }.firstOrNull()
        else -> null
    }

    private fun abrirEnlace(url: String) {
        try {
            act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) { }
    }

    private fun mostrarLimite() {
        val mb = prefs.getLong("limiteAviso", 500L)
        act.findViewById<TextView>(R.id.limiteActual).text =
            limites.firstOrNull { it.first == mb }?.second ?: "$mb MB"
    }

    /** 1, 2 o 3 descargas al mismo tiempo */
    private fun elegirSimultaneas(raiz: View) {
        val opciones = arrayOf(
            tr("1 (una por una)", "1 (one at a time)"),
            tr("2 (recomendado)", "2 (recommended)"),
            tr("3 (más rápido con buen internet)", "3 (faster on good internet)")
        )
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Descargas a la vez", "Simultaneous downloads"))
            .setSingleChoiceItems(opciones, DescargaService.simultaneas(act) - 1) { d, i ->
                prefs.edit().putInt("simultaneas", i + 1).apply()
                raiz.findViewById<TextView>(R.id.simultaneasActual).text = (i + 1).toString()
                if (Cola.hayActivas()) DescargaService.iniciar(act)
                d.dismiss()
            }
            .show()
    }

    private fun elegirLimite() {
        val mb = prefs.getLong("limiteAviso", 500L)
        val actual = limites.indexOfFirst { it.first == mb }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Avisar si un archivo pesa más de", "Warn me if a file is larger than"))
            .setSingleChoiceItems(limites.map { it.second }.toTypedArray(), actual) { d, i ->
                prefs.edit().putLong("limiteAviso", limites[i].first).apply()
                mostrarLimite()
                d.dismiss()
            }
            .show()
    }

    private fun mostrarCalidad() {
        val clave = prefs.getString("calidad", "mejor") ?: "mejor"
        calidadActual.text = calidades.firstOrNull { it.first == clave }?.second
            ?: (if (clave.startsWith("h")) "${clave.drop(1)}p" else tr("Mejor disponible", "Best available"))
    }

    private val idiomas = listOf("auto", "es", "en")

    private fun nombreIdioma(clave: String) = when (clave) {
        "es" -> "Español"
        "en" -> "English"
        else -> tr("Automático", "Automatic")
    }

    private fun refrescarIdioma(raiz: View) {
        raiz.findViewById<TextView>(R.id.idiomaActual).text = nombreIdioma(Idioma.elegido(act))
    }

    /** Español, English o el del teléfono. La app se recarga sola en el idioma nuevo */
    private fun elegirIdioma() {
        val actual = idiomas.indexOf(Idioma.elegido(act)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Idioma", "Language"))
            .setSingleChoiceItems(idiomas.map { nombreIdioma(it) }.toTypedArray(), actual) { d, i ->
                d.dismiss()
                if (i != actual) Idioma.cambiar(act, idiomas[i])
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun mostrarFormatoAudio(raiz: View) {
        raiz.findViewById<TextView>(R.id.formatoAudioActual).text =
            Formatos.formatoAudio(prefs.getString("formatoAudio", "mp3")).nombre
    }

    /** MP3, M4A, Opus o FLAC para "Solo audio" */
    private fun elegirFormatoAudio(raiz: View) {
        val actual = Formatos.formatosAudio.indexOf(Formatos.formatoAudio(prefs.getString("formatoAudio", "mp3")))
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Formato de audio", "Audio format"))
            .setSingleChoiceItems(Formatos.formatosAudio.map { tr(it.es, it.en) }.toTypedArray(), actual) { d, i ->
                prefs.edit().putString("formatoAudio", Formatos.formatosAudio[i].clave).apply()
                mostrarFormatoAudio(raiz)
                d.dismiss()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun elegirCalidad() {
        val clave = prefs.getString("calidad", "mejor") ?: "mejor"
        val actual = calidades.indexOfFirst { it.first == clave }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Calidad favorita", "Favorite quality"))
            .setSingleChoiceItems(calidades.map { it.second }.toTypedArray(), actual) { d, i ->
                prefs.edit().putString("calidad", calidades[i].first).apply()
                mostrarCalidad()
                d.dismiss()
            }
            .show()
    }

    private fun construirPaleta() {
        val d = act.resources.displayMetrics.density
        val tam = (40 * d).toInt()
        val margen = (6 * d).toInt()
        val actual = if (Tema.usaFondo(act)) -1 else Tema.indiceColor(act)
        nombreColor.text = if (actual >= 0) Paleta.colores[actual].nombre else tr("Fondo de pantalla", "Wallpaper")
        val punto = puntoColor
        if (actual >= 0) {
            punto.visibility = View.VISIBLE
            punto.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(Paleta.colores[actual].hex))
            }
        } else {
            punto.visibility = View.GONE
        }

        paleta.removeAllViews()
        Paleta.colores.forEachIndexed { i, c ->
            val circulo = FrameLayout(act)
            circulo.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(c.hex))
                if (i == actual) setStroke((3 * d).toInt(), Color.WHITE)
            }
            circulo.elevation = if (i == actual) 6 * d else 1 * d
            if (i == actual) {
                circulo.addView(TextView(act).apply {
                    text = "✓"
                    setTextColor(Color.WHITE)
                    textSize = 18f
                    gravity = Gravity.CENTER
                }, FrameLayout.LayoutParams(tam, tam))
            }
            circulo.contentDescription = c.nombre
            circulo.isClickable = true
            Efectos.rebote(circulo)
            circulo.setOnClickListener {
                if (i != actual) {
                    Tema.guardarColor(act, i)
                    act.recreate()
                }
            }
            paleta.addView(circulo, GridLayout.LayoutParams().apply {
                width = tam; height = tam
                setMargins(margen, margen, margen, margen)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setGravity(Gravity.CENTER)
            })
        }
    }

    fun refrescarMotor() {
        val ultima = prefs.getLong("ultimaActualizacion", 0L)
        val nombreVersion = try {
            act.packageManager.getPackageInfo(act.packageName, 0).versionName
        } catch (e: Exception) { "" }
        if (ultima == 0L) {
            infoMotor.text = tr("Se actualiza solo una vez al día", "Updates itself once a day")
            version.text = tr("Versión $nombreVersion", "Version $nombreVersion")
        } else {
            val cuando = if (DateUtils.isToday(ultima))
                tr("hoy ", "today ") + DateFormat.format("HH:mm", Date(ultima))
            else DateFormat.format("dd/MM/yyyy HH:mm", Date(ultima)).toString()
            infoMotor.text = tr("Actualizado $cuando", "Updated $cuando")
            val alDia = System.currentTimeMillis() - ultima < 24L * 60 * 60 * 1000
            version.text = tr("Versión $nombreVersion · ", "Version $nombreVersion · ") + if (alDia) tr("Motor al día", "Engine up to date") else tr("Motor por actualizar", "Engine needs update")
        }
    }

    fun mostrarEstadoMotor(texto: String) {
        infoMotor.text = texto
    }
}
