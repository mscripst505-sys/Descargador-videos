package com.felipe.descargador

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.LinearProgressIndicator
import android.graphics.Color
import android.widget.Toast
import kotlinx.coroutines.Job
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SECCION = "seccion"
    }

    /** Opción de calidad: texto visible, clave para recordarla y argumentos para yt-dlp */
    private data class Opcion(val texto: String, val clave: String, val altura: Int, val args: List<String>) {
        override fun toString() = texto
    }

    private lateinit var enlace: EditText
    private lateinit var panelVideo: View
    private lateinit var miniatura: ImageView
    private lateinit var titulo: TextView
    private lateinit var calidades: Spinner
    private lateinit var btnBuscar: Button
    private lateinit var btnDescargar: Button
    private lateinit var navegacion: BottomNavigationView
    private lateinit var particulas: ParticulasView
    private lateinit var historial: HistorialSeccion
    private lateinit var opciones: OpcionesSeccion
    private var trabajoActualizacion: Job? = null
    private var ultimoSugerido: String? = null
    private var descargasListas = -1
    private lateinit var progreso: LinearProgressIndicator
    private lateinit var estado: TextView
    private lateinit var panelCola: View
    private lateinit var listaCola: LinearLayout

    private var enlaceConsultado: String? = null
    private var tituloConsultado: String = ""
    private var ocupado = false

    private val prefs by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Tema.aplicarColor(this)
        Efectos.activo = getSharedPreferences("ajustes", MODE_PRIVATE).getBoolean("efectos", true)
        setContentView(R.layout.activity_main)

        enlace = findViewById(R.id.enlace)
        panelVideo = findViewById(R.id.panelVideo)
        miniatura = findViewById(R.id.miniatura)
        titulo = findViewById(R.id.titulo)
        calidades = findViewById(R.id.calidades)
        btnBuscar = findViewById(R.id.btnBuscar)
        btnDescargar = findViewById(R.id.btnDescargar)
        navegacion = findViewById(R.id.navegacion)
        particulas = findViewById(R.id.particulas)
        historial = HistorialSeccion(this, findViewById(R.id.seccionHistorial)) {
            navegacion.selectedItemId = R.id.nav_inicio
        }
        opciones = OpcionesSeccion(this, findViewById(R.id.seccionOpciones)) { actualizarMotor(manual = true) }
        progreso = findViewById(R.id.progreso)
        estado = findViewById(R.id.estado)
        panelCola = findViewById(R.id.panelCola)
        listaCola = findViewById(R.id.listaCola)

        findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.campoEnlace)
            .setEndIconOnClickListener { pegar() }
        findViewById<Button>(R.id.btnVerTodo).setOnClickListener { navegacion.selectedItemId = R.id.nav_buscar }
        btnBuscar.setOnClickListener { buscarCalidades() }
        btnDescargar.setOnClickListener {
            lanzarParticulas(it)
            agregarALaCola()
        }
        findViewById<Button>(R.id.btnLimpiar).setOnClickListener { Cola.limpiarTerminadas() }

        navegacion.setOnItemSelectedListener { item ->
            if (Efectos.activo) navegacion.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarSeccion(item.itemId)
            true
        }
        navegacion.setOnItemReselectedListener { }
        Efectos.aplicarATodo(findViewById(R.id.seccionInicio))
        findViewById<View>(R.id.logo).apply {
            isClickable = true
            Efectos.rebote(this)
            setOnClickListener { lanzarParticulas(this) }
        }
        enlace.setOnEditorActionListener { _, accion, _ ->
            if (accion == EditorInfo.IME_ACTION_GO) { buscarCalidades(); true } else false
        }

        pedirPermisos()
        if (!Cola.hayActivas()) Archivos.limpiarTemporales()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Cola.tareas.collect {
                    mostrarCola(it)
                    // Recargar archivos solo cuando termina una descarga (no en cada % de avance)
                    val listos = it.count { t -> t.estado == Estado.LISTO }
                    if (listos != descargasListas) {
                        descargasListas = listos
                        actualizarInicio()
                        if (navegacion.selectedItemId == R.id.nav_buscar) historial.recargar()
                    }
                }
            }
        }

        // "Atrás": primero sale del modo selección; si estás en otra pestaña, vuelve a Inicio
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    navegacion.selectedItemId == R.id.nav_buscar && historial.manejarAtras() -> {}
                    navegacion.selectedItemId != R.id.nav_inicio ->
                        navegacion.selectedItemId = R.id.nav_inicio
                    else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
                }
            }
        })

        mostrarSeccion(navegacion.selectedItemId)
        if (savedInstanceState == null && prefs.getBoolean("bienvenida", true)) mostrarBienvenida()
        mostrarAvisoSiFalta()
        abrirSeccionPedida(intent)
        recibirCompartido(intent)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        mostrarSeccion(navegacion.selectedItemId)
    }

    override fun onResume() {
        super.onResume()
        actualizarInicio()
        actualizarSiToca()
        if (navegacion.selectedItemId == R.id.nav_buscar) historial.recargar()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) sugerirPortapapeles()
    }

    /** Si hay un enlace nuevo copiado, ofrece descargarlo */
    private fun sugerirPortapapeles() {
        if (!prefs.getBoolean("portapapeles", true)) return
        if (ocupado || navegacion.selectedItemId != R.id.nav_inicio) return
        val texto = try {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            // Solo lee el portapapeles si hay algo copiado nuevo (evita avisos repetidos de Android)
            val desc = cm.primaryClipDescription ?: return
            if (!desc.hasMimeType("text/*")) return
            if (Build.VERSION.SDK_INT >= 26) {
                val marca = desc.timestamp
                if (marca != 0L && marca == prefs.getLong("ultimoClip", 0L)) return
                prefs.edit().putLong("ultimoClip", marca).apply()
            }
            cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (e: Exception) { null }
        val url = extraerEnlace(texto) ?: return
        if (ultimoSugerido == null) ultimoSugerido = prefs.getString("ultimoSugerido", null)
        if (url == ultimoSugerido || url == enlaceConsultado || url == enlace.text?.toString()) return
        ultimoSugerido = url
        prefs.edit().putString("ultimoSugerido", url).apply()
        // Ventana al centro: así no la tapa el aviso de Android "Kitsu pegó información del portapapeles"
        val corto = if (url.length > 60) url.take(57) + "…" else url
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_enlace)
            .setTitle("¿Descargar este enlace?")
            .setMessage("Copiaste un enlace:\n\n$corto")
            .setPositiveButton("Descargar") { _, _ ->
                enlace.setText(url)
                buscarCalidades()
            }
            .setNegativeButton("Ahora no", null)
            .show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirSeccionPedida(intent)
        recibirCompartido(intent)
    }

    /** Aviso de uso: se muestra una sola vez, al abrir Kitsu por primera vez */
    private fun mostrarAvisoSiFalta() {
        if (prefs.getBoolean("avisoAceptado", false)) return
        MaterialAlertDialogBuilder(this)
            .setTitle("Aviso de uso")
            .setMessage(R.string.aviso_uso)
            .setCancelable(false)
            .setPositiveButton("Acepto") { _, _ ->
                prefs.edit().putBoolean("avisoAceptado", true).apply()
            }
            .setNegativeButton("Salir") { _, _ -> finish() }
            .show()
    }

    // ---------- Pantalla de bienvenida ----------

    private fun mostrarBienvenida() {
        val capa = findViewById<View>(R.id.bienvenida)
        val zorro = findViewById<View>(R.id.bienvenidaZorro)
        val nombre = findViewById<View>(R.id.bienvenidaNombre)
        val saludo = findViewById<View>(R.id.bienvenidaSaludo)
        capa.visibility = View.VISIBLE
        capa.alpha = 1f
        zorro.scaleX = 0.3f; zorro.scaleY = 0.3f
        nombre.translationY = 40f; saludo.translationY = 40f

        // 1) El zorro aparece rebotando
        zorro.animate().scaleX(1f).scaleY(1f).setDuration(550)
            .setInterpolator(android.view.animation.OvershootInterpolator(2.5f))
            .withEndAction {
                // 2) Saluda moviéndose de lado a lado
                android.animation.ObjectAnimator.ofFloat(zorro, "rotation", 0f, -14f, 12f, -9f, 6f, 0f)
                    .setDuration(750).start()
            }.start()
        // 3) Aparecen el nombre y el saludo
        nombre.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(400).start()
        saludo.animate().alpha(1f).translationY(0f).setStartDelay(550).setDuration(400).start()
        // 4) Se desvanece y queda Inicio
        capa.animate().alpha(0f).setStartDelay(1900).setDuration(350)
            .withEndAction { capa.visibility = View.GONE }.start()
    }

    // ---------- Inicio: estadísticas y recientes ----------

    private fun actualizarInicio() {
        val archivos = Archivos.descargas()
        val n = archivos.size
        findViewById<TextView>(R.id.statDescargas).text = if (n == 1) "1 descarga" else "$n descargas"
        findViewById<TextView>(R.id.statPeso).text = Archivos.tamano(archivos.sumOf { it.length() })

        val panel = findViewById<View>(R.id.panelRecientes)
        val lista = findViewById<LinearLayout>(R.id.listaRecientes)
        panel.visibility = if (n == 0) View.GONE else View.VISIBLE
        lista.removeAllViews()
        val inflador = LayoutInflater.from(this)
        archivos.take(8).forEach { f ->
            val v = inflador.inflate(R.layout.item_reciente, lista, false)
            v.findViewById<TextView>(R.id.recNombre).text = Archivos.nombreBonito(f)
            val img = v.findViewById<ImageView>(R.id.recMini)
            img.setImageResource(
                if (Archivos.esAudio(f)) android.R.drawable.ic_lock_silent_mode_off
                else android.R.drawable.ic_media_play
            )
            img.scaleType = ImageView.ScaleType.CENTER
            lifecycleScope.launch {
                val bmp = withContext(Dispatchers.IO) { Archivos.miniatura(this@MainActivity, f, 280) }
                if (bmp != null) {
                    img.scaleType = ImageView.ScaleType.CENTER_CROP
                    img.setImageBitmap(bmp)
                }
            }
            v.setOnClickListener { abrirArchivo(f) }
            Efectos.rebote(v)
            lista.addView(v)
        }
    }

    private fun abrirArchivo(f: java.io.File) {
        ReproductorActivity.abrir(this, listOf(f), 0)
    }

    // ---------- Secciones ----------

    private fun mostrarSeccion(id: Int) {
        findViewById<View>(R.id.seccionInicio).visibility = if (id == R.id.nav_inicio) View.VISIBLE else View.GONE
        findViewById<View>(R.id.seccionHistorial).visibility = if (id == R.id.nav_buscar) View.VISIBLE else View.GONE
        findViewById<View>(R.id.seccionOpciones).visibility = if (id == R.id.nav_opciones) View.VISIBLE else View.GONE
        when (id) {
            R.id.nav_buscar -> historial.recargar()
            R.id.nav_inicio -> actualizarInicio()
            R.id.nav_opciones -> opciones.refrescarMotor()
        }
    }

    private fun abrirSeccionPedida(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_SECCION)) {
            "historial" -> navegacion.selectedItemId = R.id.nav_buscar
            "inicio" -> navegacion.selectedItemId = R.id.nav_inicio
        }
        intent?.removeExtra(EXTRA_SECCION)
    }

    private fun lanzarParticulas(boton: View) {
        if (!prefs.getBoolean("particulas", true)) return
        val b = IntArray(2); val p = IntArray(2)
        boton.getLocationInWindow(b); particulas.getLocationInWindow(p)
        val x = (b[0] - p[0] + boton.width / 2).toFloat()
        val y = (b[1] - p[1] + boton.height / 2).toFloat()
        val primario = MaterialColors.getColor(boton, androidx.appcompat.R.attr.colorPrimary)
        val colores = listOf(
            primario, primario,
            Color.parseColor("#FFB86B"), Color.parseColor("#FF6B9A"),
            Color.parseColor("#6BE4FF"), Color.parseColor("#FFE66B"), Color.WHITE
        )
        particulas.explotar(x, y, colores)
    }

    // ---------- Entrada del enlace ----------

    private fun extraerEnlace(texto: String?): String? {
        if (texto == null) return null
        return Regex("https?://\\S+").find(texto)?.value
    }

    private fun recibirCompartido(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val url = extraerEnlace(intent.getStringExtra(Intent.EXTRA_TEXT))
            if (url != null) {
                enlace.setText(url)
                buscarCalidades()
            }
            intent.action = null
        }
    }

    private fun pegar() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val texto = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        val url = extraerEnlace(texto)
        if (url != null) {
            enlace.setText(url)
            buscarCalidades()
        } else {
            estado.text = "No hay ningún enlace copiado."
        }
    }

    // ---------- Consultar calidades ----------

    private fun buscarCalidades() {
        if (ocupado) return
        val url = extraerEnlace(enlace.text?.toString())
        if (url == null) {
            estado.text = "Escribe o pega un enlace válido (que empiece con http)."
            return
        }
        panelVideo.visibility = View.GONE
        ultimoSugerido = url
        if (pareceLista(url)) revisarLista(url) else consultarVideo(url)
    }

    // ---------- Listas de reproducción ----------

    private data class Entrada(val url: String, val titulo: String)

    private fun pareceLista(url: String) =
        Regex("list=|/playlist|/sets/|/album|/channel/|/@[^/]+/videos", RegexOption.IGNORE_CASE).containsMatchIn(url)

    private fun revisarLista(url: String) {
        ponerOcupado(true, "Revisando la lista…")
        lifecycleScope.launch {
            trabajoActualizacion?.join()
            val entradas = withContext(Dispatchers.IO) {
                try {
                    val r = YoutubeDLRequest(url).apply {
                        addOption("--flat-playlist")
                        addOption("--yes-playlist")
                        addOption("-I", "1:300")
                        addOption("--print", "%(url)s\t%(title)s")
                    }
                    YoutubeDL.getInstance().execute(r).out.lines()
                        .mapNotNull { linea ->
                            val partes = linea.split("\t")
                            val u = partes.getOrNull(0)?.trim() ?: ""
                            if (u.startsWith("http")) Entrada(u, partes.getOrNull(1)?.trim() ?: "Video") else null
                        }
                } catch (e: Exception) { emptyList() }
            }
            ponerOcupado(false, "")
            if (entradas.size <= 1) { consultarVideo(url); return@launch }

            val clave = prefs.getString("calidad", "mejor") ?: "mejor"
            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle("Lista de reproducción")
                .setMessage("Encontré ${entradas.size} videos.\nSe agregan a la cola con tu calidad favorita: ${nombreCalidad(clave)}.")
                .setPositiveButton("Toda la lista") { _, _ -> agregarLista(entradas, clave) }
                .setNeutralButton("Solo este video") { _, _ -> consultarVideo(url) }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun nombreCalidad(clave: String) = when {
        clave == "audio" -> "solo audio (MP3)"
        clave.startsWith("h") -> "${clave.drop(1)}p"
        else -> "la mejor disponible"
    }

    private fun argsDeClave(clave: String): List<String> = when {
        clave == "audio" -> argsAudio()
        clave.startsWith("h") -> argsVideo(clave.drop(1).toIntOrNull())
        else -> argsVideo(null)
    }

    private fun agregarLista(entradas: List<Entrada>, clave: String) {
        val args = argsDeClave(clave)
        entradas.forEach { e ->
            Cola.agregar(Tarea(id = Cola.nuevoId(), url = e.url, titulo = e.titulo, args = args))
        }
        DescargaService.iniciar(this)
        enlace.setText("")
        estado.text = "Se agregaron ${entradas.size} videos a la cola."
    }

    // ---------- Un solo video ----------

    private fun consultarVideo(url: String, reintento: Boolean = false) {
        ponerOcupado(true, "Buscando el video…")
        lifecycleScope.launch {
            trabajoActualizacion?.join()
            try {
                val info = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).apply { addOption("--no-playlist") })
                }
                val formatos = info.formats ?: arrayListOf()
                val videos = formatos.filter { it.vcodec != null && it.vcodec != "none" && it.height > 0 }
                val alturas = videos.map { it.height }.distinct().sortedDescending()
                val duracion = (info.duration ?: 0).toDouble()

                // Peso estimado de un formato: bitrate × duración
                fun peso(kbps: Number?): Long {
                    val k = (kbps ?: 0).toDouble()
                    return if (k > 0 && duracion > 0) (k * 1000 / 8 * duracion).toLong() else 0L
                }
                val audios = formatos.filter { (it.vcodec == null || it.vcodec == "none") && it.acodec != null && it.acodec != "none" }
                val pesoAudio = audios.maxOfOrNull { peso(it.abr) } ?: 0L
                fun pesoVideo(h: Int): Long {
                    val v = videos.filter { it.height == h }.maxOfOrNull { peso(it.tbr) } ?: 0L
                    return if (v > 0) v + pesoAudio else 0L
                }
                fun conPeso(texto: String, bytes: Long) =
                    if (bytes > 0) "$texto · ~${Archivos.tamano(bytes)}" else texto

                val opciones = mutableListOf(
                    Opcion(conPeso("Mejor calidad disponible", alturas.firstOrNull()?.let { pesoVideo(it) } ?: 0L),
                        "mejor", Int.MAX_VALUE, argsVideo(null))
                )
                alturas.forEach { h -> opciones.add(Opcion(conPeso("Video ${h}p", pesoVideo(h)), "h$h", h, argsVideo(h))) }
                // MP3 a máxima calidad ≈ 256 kbps
                val pesoMp3 = if (duracion > 0) (256_000 / 8 * duracion).toLong() else 0L
                opciones.add(Opcion(conPeso("Solo audio (MP3)", pesoMp3), "audio", -1, argsAudio()))

                calidades.adapter = ArrayAdapter(
                    this@MainActivity, android.R.layout.simple_spinner_dropdown_item, opciones
                )
                calidades.setSelection(indiceFavorito(opciones))

                tituloConsultado = info.title ?: "Video"
                titulo.text = tituloConsultado
                enlaceConsultado = url
                panelVideo.visibility = View.VISIBLE
                miniatura.visibility = View.GONE
                cargarMiniatura(info.thumbnail)
                ponerOcupado(false, "Elige la calidad y toca Descargar.")
            } catch (e: Exception) {
                enlaceConsultado = null
                val m = e.message ?: ""
                if (!reintento && (m.contains("yt-dlp -U") || m.contains("Unable to extract"))) {
                    // El sitio cambió: actualiza el motor y vuelve a intentar una vez
                    ponerOcupado(false, "Actualizando el motor de descarga…")
                    actualizarMotor(manual = false, forzar = true)
                    trabajoActualizacion?.join()
                    consultarVideo(url, reintento = true)
                } else {
                    ponerOcupado(false, "No se pudo leer el video.\n" + resumenError(e))
                }
            }
        }
    }

    /** Selecciona la calidad favorita, o la más cercana por debajo */
    private fun indiceFavorito(opciones: List<Opcion>): Int {
        val fav = prefs.getString("calidad", "mejor") ?: "mejor"
        opciones.indexOfFirst { it.clave == fav }.let { if (it >= 0) return it }
        if (fav.startsWith("h")) {
            val h = fav.drop(1).toIntOrNull() ?: return 0
            val i = opciones.indexOfFirst { it.altura in 1..h }
            if (i >= 0) return i
        }
        return 0
    }

    private fun cargarMiniatura(url: String?) {
        if (url.isNullOrBlank()) return
        lifecycleScope.launch {
            val bmp: Bitmap? = withContext(Dispatchers.IO) {
                try {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 8000
                    c.readTimeout = 8000
                    c.inputStream.use { BitmapFactory.decodeStream(it) }
                } catch (e: Exception) { null }
            }
            if (bmp != null && enlaceConsultado != null) {
                miniatura.setImageBitmap(bmp)
                miniatura.visibility = View.VISIBLE
            }
        }
    }

    private fun argsVideo(altura: Int?): List<String> {
        val f = if (altura == null) "bv*+ba/b"
        else "bv*[height<=$altura]+ba/b[height<=$altura]/b"
        val base = listOf("-f", f, "--merge-output-format", "mp4", "--no-playlist")
        // Subtítulos en español (solo los que subió el autor), incrustados en el MP4
        return if (prefs.getBoolean("subtitulos", true))
            base + listOf("--write-subs", "--sub-langs", "es.*,es", "--embed-subs")
        else base
    }

    /** MP3 con portada, título y artista incrustados */
    private fun argsAudio(): List<String> = listOf(
        "-f", "ba/b", "-x", "--audio-format", "mp3", "--audio-quality", "0",
        "--embed-thumbnail", "--convert-thumbnails", "jpg",
        "--embed-metadata", "--no-playlist"
    )

    // ---------- Cola ----------

    private fun agregarALaCola() {
        val url = enlaceConsultado ?: return
        val opcion = calidades.selectedItem as? Opcion ?: return
        prefs.edit().putString("calidad", opcion.clave).apply()

        Cola.agregar(
            Tarea(
                id = Cola.nuevoId(),
                url = url,
                titulo = tituloConsultado,
                args = opcion.args
            )
        )
        DescargaService.iniciar(this)

        // Listo para el siguiente enlace
        enlaceConsultado = null
        enlace.setText("")
        panelVideo.visibility = View.GONE
        estado.text = "Agregado a la cola. Puedes pegar otro enlace o salir de la app."
    }

    private fun mostrarCola(tareas: List<Tarea>) {
        panelCola.visibility = if (tareas.isEmpty()) View.GONE else View.VISIBLE
        listaCola.removeAllViews()
        val inflador = LayoutInflater.from(this)
        tareas.asReversed().forEach { t ->
            val v = inflador.inflate(R.layout.item_cola, listaCola, false)
            v.findViewById<TextView>(R.id.colaTitulo).text = t.titulo
            v.findViewById<TextView>(R.id.colaEstado).text = when (t.estado) {
                Estado.EN_ESPERA -> "En espera"
                Estado.DESCARGANDO -> "Descargando · ${t.mensaje}"
                Estado.LISTO -> "✓ Descargado"
                Estado.ERROR -> "✗ Error: ${t.mensaje}"
                Estado.CANCELADO -> "Cancelada"
            }
            val barra = v.findViewById<LinearProgressIndicator>(R.id.colaProgreso)
            barra.visibility = if (t.estado == Estado.DESCARGANDO) View.VISIBLE else View.GONE
            barra.progress = t.progreso
            val cancelar = v.findViewById<ImageButton>(R.id.colaCancelar)
            cancelar.visibility = if (t.activa) View.VISIBLE else View.GONE
            cancelar.setOnClickListener { DescargaService.cancelar(t.id) }
            Efectos.rebote(cancelar)
            if (t.estado == Estado.LISTO) {
                v.setOnClickListener { navegacion.selectedItemId = R.id.nav_buscar }
            }
            listaCola.addView(v)
        }
    }

    // ---------- Actualizar yt-dlp ----------

    /** Actualiza yt-dlp en silencio como máximo una vez al día */
    /** Número de versión de Kitsu instalado */
    private fun versionApp(): Long = try {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (e: Exception) { 0L }

    private fun actualizarSiToca() {
        val ultima = prefs.getLong("ultimaActualizacion", 0L)
        // Al instalar una versión nueva de Kitsu, el motor vuelve al que trae el APK: hay que actualizarlo
        val mismaVersion = prefs.getLong("motorVersionApp", -1L) == versionApp()
        if (mismaVersion && System.currentTimeMillis() - ultima < 24L * 60 * 60 * 1000) return
        if (Cola.hayActivas() || trabajoActualizacion?.isActive == true) return
        actualizarMotor(manual = false)
    }

    private fun actualizarMotor(manual: Boolean, forzar: Boolean = false) {
        if (trabajoActualizacion?.isActive == true) return
        if (Cola.hayActivas()) {
            if (manual) Toast.makeText(this, "Espera a que terminen las descargas.", Toast.LENGTH_SHORT).show()
            return
        }
        if (manual) opciones.mostrarEstadoMotor("Actualizando…")
        trabajoActualizacion = lifecycleScope.launch {
            try {
                val r = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext)
                }
                prefs.edit()
                    .putLong("ultimaActualizacion", System.currentTimeMillis())
                    .putLong("motorVersionApp", versionApp())
                    .apply()
                opciones.refrescarMotor()
                if (manual) {
                    val msg = if (r == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE)
                        "El motor ya está al día" else "Motor actualizado"
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                opciones.refrescarMotor()
                if (manual) Toast.makeText(this@MainActivity, "No se pudo actualizar", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------- Utilidades ----------

    private fun ponerOcupado(si: Boolean, mensaje: String) {
        ocupado = si
        estado.text = mensaje
        progreso.visibility = if (si) View.VISIBLE else View.GONE
        btnBuscar.isEnabled = !si
        btnDescargar.isEnabled = !si
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        actualizarInicio()
        historial.recargar()
    }

    private fun pedirPermisos() {
        val faltan = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) faltan.add(Manifest.permission.POST_NOTIFICATIONS)
        // Leer videos y audios ya descargados (también los de instalaciones anteriores)
        val lectura = if (Build.VERSION.SDK_INT >= 33)
            listOf("android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO")
        else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        lectura.forEach {
            if (ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED) faltan.add(it)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) faltan.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        if (faltan.isNotEmpty()) ActivityCompat.requestPermissions(this, faltan.toTypedArray(), 1)
    }
}
