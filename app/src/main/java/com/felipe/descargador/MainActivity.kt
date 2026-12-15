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
    private data class Opcion(
        val texto: String, val clave: String, val altura: Int, val args: List<String>, val bytes: Long = 0L
    ) {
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
    private var duracionConsultada: Int = 0
    private var ocupado = false

    private val prefs by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }
    private val avisoVersion by lazy { AvisoActualizacion(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Idioma.actualizar(this)
        Tema.aplicarColor(this)
        Efectos.activo = getSharedPreferences("ajustes", MODE_PRIVATE).getBoolean("efectos", true)
        setContentView(R.layout.activity_main)

        enlace = findViewById(R.id.enlace)
        panelVideo = findViewById(R.id.panelVideo)
        miniatura = findViewById(R.id.miniatura)
        titulo = findViewById(R.id.titulo)
        calidades = findViewById(R.id.calidades)
        btnBuscar = findViewById(R.id.btnBuscar)
        enlazarRedes()
        btnDescargar = findViewById(R.id.btnDescargar)
        navegacion = findViewById(R.id.navegacion)
        particulas = findViewById(R.id.particulas)
        historial = HistorialSeccion(this, findViewById(R.id.seccionHistorial)) {
            navegacion.selectedItemId = R.id.nav_inicio
        }
        opciones = OpcionesSeccion(this, findViewById(R.id.seccionOpciones),
            alBuscarVersion = { avisoVersion.revisar(manual = true) }) { actualizarMotor(manual = true) }
        progreso = findViewById(R.id.progreso)
        estado = findViewById(R.id.estado)
        panelCola = findViewById(R.id.panelCola)
        listaCola = findViewById(R.id.listaCola)

        findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.campoEnlace)
            .setEndIconOnClickListener { pegar() }
        findViewById<Button>(R.id.btnVerTodo).setOnClickListener { navegacion.selectedItemId = R.id.nav_buscar }
        btnBuscar.setOnClickListener { buscarCalidades() }
        btnDescargar.setOnClickListener { agregarALaCola(it) }
        findViewById<Button>(R.id.btnLimpiar).setOnClickListener { Cola.limpiarTerminadas() }
        findViewById<Button>(R.id.btnCancelarTodo).setOnClickListener {
            val n = Cola.tareas.value.count { it.activa }
            MaterialAlertDialogBuilder(this)
                .setTitle(tr("¿Cancelar todo?", "Cancel everything?"))
                .setMessage(tr("Se cancelarán $n descargas pendientes. Lo que ya terminó no se borra.", "$n pending downloads will be cancelled. Finished files are kept."))
                .setPositiveButton(tr("Cancelar todo", "Cancel all")) { _, _ -> DescargaService.cancelarTodas() }
                .setNegativeButton(tr("Seguir descargando", "Keep downloading"), null)
                .show()
        }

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
        // Si quedaron descargas pendientes de antes (Android cerró la app), se retoman
        if (Cola.hayActivas()) DescargaService.iniciar(this)
        else Archivos.limpiarTemporales(Cola.tareas.value.filter { it.activa }.map { it.id }.toSet())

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
        avisoVersion.alVolver()
        avisoVersion.revisar(manual = false)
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
        val urls = Enlaces.extraer(texto)
        val url = urls.firstOrNull() ?: return
        val juntos = urls.joinToString(" ")
        if (ultimoSugerido == null) ultimoSugerido = prefs.getString("ultimoSugerido", null)
        if (url == ultimoSugerido || juntos == ultimoSugerido || url == enlaceConsultado || juntos == enlace.text?.toString()) return
        ultimoSugerido = juntos
        prefs.edit().putString("ultimoSugerido", juntos).apply()
        // Ventana al centro: así no la tapa el aviso de Android "NeonFox pegó información del portapapeles"
        val (titulo, mensaje) = if (urls.size > 1)
            tr("¿Descargar estos enlaces?", "Download these links?") to tr("Copiaste ${urls.size} enlaces.", "You copied ${urls.size} links.")
        else tr("¿Descargar este enlace?", "Download this link?") to tr("Copiaste un enlace:\n\n${Enlaces.corto(url, 60)}", "You copied a link:\n\n${Enlaces.corto(url, 60)}")
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_enlace)
            .setTitle(titulo)
            .setMessage(mensaje)
            .setPositiveButton(tr("Descargar", "Download")) { _, _ ->
                enlace.setText(juntos)
                buscarCalidades()
            }
            .setNegativeButton(tr("Ahora no", "Not now"), null)
            .show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirSeccionPedida(intent)
        recibirCompartido(intent)
    }

    /** Aviso de uso: se muestra una sola vez, al abrir NeonFox por primera vez */
    private fun mostrarAvisoSiFalta() {
        if (prefs.getBoolean("avisoAceptado", false)) return
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Aviso de uso", "Usage notice"))
            .setMessage(R.string.aviso_uso)
            .setCancelable(false)
            .setPositiveButton(tr("Acepto", "I agree")) { _, _ ->
                prefs.edit().putBoolean("avisoAceptado", true).apply()
            }
            .setNegativeButton(tr("Salir", "Exit")) { _, _ -> finish() }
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
        findViewById<TextView>(R.id.statDescargas).text = if (n == 1) tr("1 descarga", "1 download") else tr("$n descargas", "$n downloads")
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

    // ---------- Recuadros de redes sociales ----------

    /** Cada recuadro abre la app oficial (con tu sesión); si no está instalada, abre la página web */
    private fun enlazarRedes() {
        val redes = listOf(
            Triple(R.id.chipTiktok, listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), "https://www.tiktok.com"),
            Triple(R.id.chipYoutube, listOf("com.google.android.youtube"), "https://m.youtube.com"),
            Triple(R.id.chipInstagram, listOf("com.instagram.android"), "https://www.instagram.com"),
            Triple(R.id.chipFacebook, listOf("com.facebook.katana"), "https://m.facebook.com"),
            Triple(R.id.chipX, listOf("com.twitter.android"), "https://x.com"),
            Triple(R.id.chipReddit, listOf("com.reddit.frontpage"), "https://www.reddit.com")
        )
        for ((id, paquetes, web) in redes) {
            val chip = findViewById<com.google.android.material.chip.Chip>(id) ?: continue
            chip.setOnClickListener { abrirRed(paquetes, web) }
            ponerIcono(chip, chip.text.toString(), paquetes, web)
        }
        construirSitios()
        ponerChipEstados()
    }

    /** Recuadro fijo al inicio: estados de WhatsApp */
    private fun ponerChipEstados() {
        val grupo = findViewById<com.google.android.material.chip.ChipGroup>(R.id.grupoRedes) ?: return
        if (grupo.findViewWithTag<View>("estados") != null) return
        val c = layoutInflater.inflate(R.layout.chip_sitio, grupo, false) as com.google.android.material.chip.Chip
        c.text = tr("Estados de WhatsApp", "WhatsApp statuses")
        c.tag = "estados"
        grupo.addView(c, 0)
        ponerIcono(c, "WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b"), "https://www.whatsapp.com")
        c.setOnClickListener { startActivity(Intent(this, EstadosActivity::class.java)) }
    }

    /**
     * Ícono del recuadro: el de la app instalada; si no está, el que publica el sitio (guardado o descargado);
     * mientras tanto, la inicial del nombre en un círculo de color.
     */
    private fun ponerIcono(chip: com.google.android.material.chip.Chip, nombre: String, paquetes: List<String>, url: String) {
        fun mostrar(d: android.graphics.drawable.Drawable) {
            chip.chipIcon = d
            chip.chipIconTint = null
            chip.isChipIconVisible = true
            chip.chipIconSize = 20 * resources.displayMetrics.density
        }
        val deApp = paquetes.firstNotNullOfOrNull { p ->
            try { packageManager.getApplicationIcon(p) } catch (e: Exception) { null }
        }
        if (deApp != null) { mostrar(deApp); return }
        val guardado = Iconos.guardado(this, url)
        if (guardado != null) { mostrar(guardado); return }
        mostrar(Iconos.inicial(this, nombre))
        lifecycleScope.launch {
            val d = withContext(Dispatchers.IO) { Iconos.descargar(this@MainActivity, url) }
            if (d != null && chip.isAttachedToWindow) mostrar(d)
        }
    }

    // ---------- Sitios propios del usuario ----------

    private fun leerSitios() = Sitios.deJson(prefs.getString("sitios", null))

    private fun guardarSitios(lista: List<Sitio>) {
        prefs.edit().putString("sitios", Sitios.aJson(lista)).apply()
        construirSitios()
    }

    /** Pone los recuadros propios y el de tr("＋ Agregar sitio", "＋ Add site") antes de "y más de 1000 sitios" */
    private fun construirSitios() {
        val grupo = findViewById<com.google.android.material.chip.ChipGroup>(R.id.grupoRedes) ?: return
        val mas = findViewById<View>(R.id.chipMas)
        for (i in grupo.childCount - 1 downTo 0) {
            val v = grupo.getChildAt(i)
            if (v.tag == "sitio") grupo.removeViewAt(i)
        }
        fun nuevoChip(texto: String): com.google.android.material.chip.Chip {
            val c = layoutInflater.inflate(R.layout.chip_sitio, grupo, false) as com.google.android.material.chip.Chip
            c.text = texto
            c.tag = "sitio"
            grupo.addView(c, grupo.indexOfChild(mas).coerceAtLeast(0))
            return c
        }
        val lista = leerSitios()
        lista.forEachIndexed { i, sitio ->
            nuevoChip(sitio.nombre).apply {
                setOnClickListener { abrirRed(emptyList(), sitio.url) }
                ponerIcono(this, sitio.nombre, emptyList(), sitio.url)
                setOnLongClickListener { opcionesSitio(i); true }
            }
        }
        if (lista.size < Sitios.MAXIMO) {
            nuevoChip(tr("＋ Agregar sitio", "＋ Add site")).setOnClickListener { editarSitio(null) }
        }
    }

    private fun opcionesSitio(i: Int) {
        val sitio = leerSitios().getOrNull(i) ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(sitio.nombre)
            .setMessage(sitio.url)
            .setPositiveButton(tr("Editar", "Edit")) { _, _ -> editarSitio(i) }
            .setNegativeButton(tr("Borrar", "Delete")) { _, _ ->
                guardarSitios(leerSitios().filterIndexed { j, _ -> j != i })
                estado.text = tr("Se borró \"${sitio.nombre}\".", "\"${sitio.nombre}\" was deleted.")
            }
            .setNeutralButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    /** Agregar (i = null) o editar un sitio propio */
    private fun editarSitio(i: Int?) {
        val actual = i?.let { leerSitios().getOrNull(it) }
        val vista = layoutInflater.inflate(R.layout.dialogo_sitio, null)
        val nombre = vista.findViewById<android.widget.EditText>(R.id.nombreSitio)
        val direccion = vista.findViewById<android.widget.EditText>(R.id.direccionSitio)
        val campoNombre = vista.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.campoNombreSitio)
        val campoDireccion = vista.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.campoDireccionSitio)
        actual?.let { nombre.setText(it.nombre); direccion.setText(it.url) }

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle(if (actual == null) tr("Agregar sitio", "Add site") else tr("Editar sitio", "Edit site"))
            .setView(vista)
            .setPositiveButton(tr("Guardar", "Save"), null)
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
        // Se valida antes de cerrar para poder mostrar el error en el campo
        dialogo.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val n = nombre.text?.toString()?.trim().orEmpty()
            val u = Enlaces.normalizarSitio(direccion.text?.toString())
            campoNombre.error = if (n.isEmpty()) tr("Escribe un nombre", "Type a name") else null
            campoDireccion.error = if (u == null) tr("Escribe una dirección válida, como pinterest.com", "Type a valid address, like pinterest.com") else null
            if (n.isEmpty() || u == null) return@setOnClickListener
            val lista = leerSitios().toMutableList()
            if (i != null && i < lista.size) lista[i] = Sitio(n, u) else lista.add(Sitio(n, u))
            guardarSitios(lista)
            estado.text = if (actual == null) tr("Listo: \"$n\" ya está en tus sitios. Mantenlo presionado para editarlo.", "Done: \"$n\" is now in your sites. Long-press it to edit.") else tr("Se guardaron los cambios.", "Changes saved.")
            dialogo.dismiss()
        }
    }

    private fun abrirRed(paquetes: List<String>, web: String) {
        val app = paquetes.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        try {
            startActivity(app ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse(web)))
            if (!prefs.getBoolean("consejoCompartir", false)) {
                prefs.edit().putBoolean("consejoCompartir", true).apply()
                android.widget.Toast.makeText(this,
                    tr("Cuando veas algo que quieras guardar: Compartir → NeonFox", "When you see something you want to save: Share → NeonFox"),
                    android.widget.Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            estado.text = tr("No pude abrir la app.", "Couldn't open the app.")
        }
    }

    // ---------- Entrada del enlace ----------

    private fun extraerEnlace(texto: String?): String? = Enlaces.extraer(texto).firstOrNull()

    private fun recibirCompartido(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val urls = Enlaces.extraer(intent.getStringExtra(Intent.EXTRA_TEXT))
            if (urls.isNotEmpty()) {
                enlace.setText(urls.joinToString(" "))
                buscarCalidades()
            }
            intent.action = null
        }
    }

    private fun pegar() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val texto = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        val urls = Enlaces.extraer(texto)
        if (urls.isNotEmpty()) {
            enlace.setText(urls.joinToString(" "))
            buscarCalidades()
        } else {
            estado.text = tr("No hay ningún enlace copiado.", "There's no copied link.")
        }
    }

    // ---------- Consultar calidades ----------

    private fun buscarCalidades() {
        if (ocupado) return
        val url = extraerEnlace(enlace.text?.toString())
        if (url == null) {
            estado.text = tr("Escribe o pega un enlace válido (que empiece con http).", "Type or paste a valid link (starting with http).")
            return
        }
        panelVideo.visibility = View.GONE
        ultimoSugerido = url
        val todos = Enlaces.extraer(enlace.text?.toString())
        if (todos.size > 1) { confirmarLote(todos); return }
        if (pareceLista(url)) revisarLista(url) else consultarVideo(url)
    }

    // ---------- Varios enlaces a la vez ----------

    private fun confirmarLote(urls: List<String>) {
        val clave = prefs.getString("calidad", "mejor") ?: "mejor"
        val muestra = urls.take(5).joinToString("\n") { "• " + Enlaces.corto(it) } +
            if (urls.size > 5) tr("\n… y ${urls.size - 5} más", "\n… and ${urls.size - 5} more") else ""
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Encontré ${urls.size} enlaces", "Found ${urls.size} links"))
            .setMessage(tr("Se descargarán con tu calidad favorita: ${nombreCalidad(clave)}.\n\n$muestra", "They'll download in your favorite quality: ${nombreCalidad(clave)}.\n\n$muestra"))
            .setPositiveButton(tr("Descargar todos", "Download all")) { _, _ ->
                val args = argsDeClave(clave)
                Cola.agregarVarias(urls.map { u ->
                    Tarea(id = Cola.nuevoId(), url = u, titulo = Enlaces.corto(u), args = args)
                })
                DescargaService.iniciar(this)
                lanzarParticulas(btnBuscar)
                enlace.setText("")
                estado.text = tr("Se agregaron ${urls.size} enlaces a la cola.", "${urls.size} links added to the queue.")
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    // ---------- Listas de reproducción ----------

    private data class Entrada(val url: String, val titulo: String)

    private fun pareceLista(url: String) = Enlaces.esLista(url)

    private fun revisarLista(url: String) {
        ponerOcupado(true, tr("Revisando la lista…", "Checking the playlist…"))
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
                .setTitle(tr("Lista de reproducción", "Playlist"))
                .setMessage(tr("Encontré ${entradas.size} videos.\nSe agregan a la cola con tu calidad favorita: ${nombreCalidad(clave)}.", "Found ${entradas.size} videos.\nThey'll be queued in your favorite quality: ${nombreCalidad(clave)}."))
                .setPositiveButton(tr("Toda la lista", "Whole playlist")) { _, _ -> agregarLista(entradas, clave) }
                .setNeutralButton(tr("Solo este video", "Just this video")) { _, _ -> consultarVideo(url) }
                .setNegativeButton(tr("Cancelar", "Cancel"), null)
                .show()
        }
    }

    private fun nombreCalidad(clave: String) = when {
        clave == "audio" -> tr("solo audio (MP3)", "audio only (MP3)")
        clave.startsWith("h") -> "${clave.drop(1)}p"
        else -> tr("la mejor disponible", "the best available")
    }

    private fun argsDeClave(clave: String) =
        Formatos.deClave(clave, prefs.getBoolean("subtitulos", true), prefs.getBoolean("patrocinios", false), prefs.getString("formatoAudio", "mp3") ?: "mp3")

    private fun agregarLista(entradas: List<Entrada>, clave: String) {
        val args = argsDeClave(clave)
        Cola.agregarVarias(entradas.map { e ->
            Tarea(id = Cola.nuevoId(), url = e.url, titulo = e.titulo, args = args)
        })
        DescargaService.iniciar(this)
        enlace.setText("")
        estado.text = tr("Se agregaron ${entradas.size} videos a la cola.", "${entradas.size} videos added to the queue.")
    }

    // ---------- Un solo video ----------

    private fun consultarVideo(url: String, reintento: Boolean = false) {
        ponerOcupado(true, tr("Buscando el video…", "Looking up the video…"))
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
                    alturas.firstOrNull()?.let { pesoVideo(it) }.let { b ->
                        Opcion(conPeso(tr("Mejor calidad disponible", "Best quality available"), b ?: 0L), "mejor", Int.MAX_VALUE, argsVideo(null), b ?: 0L)
                    }
                )
                alturas.forEach { h -> pesoVideo(h).let { b -> opciones.add(Opcion(conPeso("Video ${h}p", b), "h$h", h, argsVideo(h), b)) } }
                // Peso aproximado según el formato de audio elegido en Opciones
                val fa = Formatos.formatoAudio(prefs.getString("formatoAudio", "mp3"))
                val pesoMp3 = if (duracion > 0) (fa.kbps * 1000L / 8 * duracion).toLong() else 0L
                opciones.add(Opcion(conPeso(tr("Solo audio (${fa.nombre})", "Audio only (${fa.nombre})"), pesoMp3), "audio", -1, argsAudio(), pesoMp3))
                duracionConsultada = duracion.toInt()
                if (duracionConsultada > 5) {
                    opciones.add(Opcion(tr("Solo audio, recortado ✂️", "Audio only, trimmed ✂️"), "audio_recorte", -1, Formatos.audio(false, prefs.getString("formatoAudio", "mp3") ?: "mp3"), 0L))
                }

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
                ponerOcupado(false, tr("Elige la calidad y toca Descargar.", "Choose the quality and tap Download."))
            } catch (e: Exception) {
                enlaceConsultado = null
                val m = e.message ?: ""
                if (!reintento && (m.contains("yt-dlp -U") || m.contains("Unable to extract"))) {
                    // El sitio cambió: actualiza el motor y vuelve a intentar una vez
                    ponerOcupado(false, tr("Actualizando el motor de descarga…", "Updating the download engine…"))
                    actualizarMotor(manual = false, forzar = true)
                    trabajoActualizacion?.join()
                    consultarVideo(url, reintento = true)
                } else {
                    ponerOcupado(false, tr("No se pudo leer el video.\n", "Couldn't read the video.\n") + resumenError(e))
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

    private fun argsVideo(altura: Int?) =
        Formatos.video(altura, prefs.getBoolean("subtitulos", true), prefs.getBoolean("patrocinios", false))

    private fun argsAudio() = Formatos.audio(prefs.getBoolean("patrocinios", false), prefs.getString("formatoAudio", "mp3") ?: "mp3")

    // ---------- Cola ----------

    private fun agregarALaCola(boton: View) {
        val opcion = calidades.selectedItem as? Opcion ?: return
        if (opcion.clave == "audio_recorte") { elegirRecorte(boton, opcion); return }
        // Aviso de archivos pesados (el límite se elige en Opciones; 0 = nunca avisar)
        val limiteMb = prefs.getLong("limiteAviso", 500L)
        if (limiteMb > 0 && opcion.bytes > limiteMb * 1024 * 1024) {
            MaterialAlertDialogBuilder(this)
                .setTitle(tr("Archivo pesado", "Large file"))
                .setMessage(
                    tr("Este archivo pesará aproximadamente ${Archivos.tamano(opcion.bytes)}.\n\n", "This file will be about ${Archivos.tamano(opcion.bytes)}.\n\n") +
                        tr("Asegúrate de tener espacio y, de preferencia, Wi-Fi. ¿Descargar de todas formas?", "Make sure you have space and, ideally, Wi-Fi. Download anyway?")
                )
                .setPositiveButton(tr("Descargar", "Download")) { _, _ -> confirmarDescarga(boton, opcion) }
                .setNegativeButton(tr("Elegir otra calidad", "Choose another quality"), null)
                .show()
        } else {
            confirmarDescarga(boton, opcion)
        }
    }

    private fun confirmarDescarga(boton: View, opcion: Opcion) {
        val url = enlaceConsultado ?: return
        lanzarParticulas(boton)
        prefs.edit().putString("calidad", if (opcion.clave.startsWith("audio")) "audio" else opcion.clave).apply()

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
        estado.text = tr("Agregado a la cola. Puedes pegar otro enlace o salir de la app.", "Added to the queue. You can paste another link or leave the app.")
    }

    /** Elegir el tramo del audio con una barra de dos extremos */
    private fun elegirRecorte(boton: View, opcion: Opcion) {
        val total = duracionConsultada
        val d = resources.displayMetrics.density
        val texto = TextView(this).apply { textSize = 16f; gravity = android.view.Gravity.CENTER }
        val barra = com.google.android.material.slider.RangeSlider(this).apply {
            valueFrom = 0f
            valueTo = total.toFloat()
            stepSize = 1f
            values = listOf(0f, minOf(total, 30).toFloat())
            setLabelFormatter { Formatos.tiempo(it.toInt()) }
        }
        fun actualizarTexto() {
            val (a, b) = barra.values.map { it.toInt() }
            texto.text = "${Formatos.tiempo(a)} – ${Formatos.tiempo(b)}  ·  " +
                tr("${b - a} s", "${b - a} s")
        }
        barra.addOnChangeListener { _, _, _ -> actualizarTexto() }
        actualizarTexto()
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (24 * d).toInt()
            setPadding(p, (8 * d).toInt(), p, 0)
            addView(TextView(this@MainActivity).apply {
                text = tr("Mueve los dos extremos para elegir el inicio y el final.", "Drag both ends to choose the start and the end.")
                alpha = 0.75f
            })
            addView(texto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (16 * d).toInt() })
            addView(barra, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (8 * d).toInt() })
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Recortar audio", "Trim audio"))
            .setView(caja)
            .setPositiveButton(tr("Descargar", "Download")) { _, _ ->
                val (a, b) = barra.values.map { it.toInt() }
                if (b - a < 1) return@setPositiveButton
                confirmarDescarga(boton, opcion.copy(args = opcion.args + Formatos.recorte(a, b)))
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    /** Vistas de la cola que ya están en pantalla, para no redibujarlas en cada % de avance */
    private val filasCola = LinkedHashMap<String, View>()
    private var firmaCola = ""

    /**
     * Muestra un resumen de la cola. Con listas enormes (cientos de videos) solo se dibujan
     * las filas importantes: la descarga en curso, las siguientes en espera y las últimas terminadas.
     */
    private fun mostrarCola(tareas: List<Tarea>) {
        panelCola.visibility = if (tareas.isEmpty()) View.GONE else View.VISIBLE
        val descargando = tareas.filter { it.estado == Estado.DESCARGANDO }
        val enEspera = tareas.filter { it.estado == Estado.EN_ESPERA }
        val pausadas = tareas.filter { it.estado == Estado.PAUSADO }
        val terminadas = tareas.filter { !it.activa }

        val partes = mutableListOf<String>()
        if (descargando.isNotEmpty()) partes += tr("${descargando.size} descargando", "${descargando.size} downloading")
        if (enEspera.isNotEmpty()) partes += tr("${enEspera.size} en espera", "${enEspera.size} waiting")
        if (pausadas.isNotEmpty()) partes += tr("${pausadas.size} en pausa", "${pausadas.size} paused")
        val listas = terminadas.count { it.estado == Estado.LISTO }
        if (listas > 0) partes += tr("$listas listas", "$listas done")
        val errores = terminadas.count { it.estado == Estado.ERROR }
        if (errores > 0) partes += tr("$errores con error", "$errores failed")
        findViewById<TextView>(R.id.resumenCola).text = partes.joinToString(" · ")
        findViewById<View>(R.id.btnCancelarTodo).visibility =
            if (descargando.size + enEspera.size + pausadas.size > 1) View.VISIBLE else View.GONE

        // Qué filas se muestran (máximo ~13)
        val visibles = descargando + pausadas.take(6) + enEspera.take(6) +
            terminadas.takeLast(6).asReversed()
        val ocultas = enEspera.size - enEspera.take(6).size
        val firma = visibles.joinToString("|") { it.id + it.estado } + "#$ocultas"

        if (firma == firmaCola) {
            // Misma estructura: solo se actualiza el texto y la barra de lo que avanza
            visibles.forEach { t -> filasCola[t.id]?.let { llenarFila(it, t) } }
            return
        }
        firmaCola = firma
        listaCola.removeAllViews()
        filasCola.clear()
        val inflador = LayoutInflater.from(this)
        visibles.forEachIndexed { indice, t ->
            val v = inflador.inflate(R.layout.item_cola, listaCola, false)
            llenarFila(v, t)
            filasCola[t.id] = v
            listaCola.addView(v)
            // Después de las que esperan, un aviso de cuántas más hay
            if (ocultas > 0 && indice == descargando.size + enEspera.take(6).size - 1) {
                listaCola.addView(TextView(this).apply {
                    text = tr("… y $ocultas más en espera", "… and $ocultas more waiting")
                    alpha = 0.7f
                    setPadding(0, 8, 0, 16)
                })
            }
        }
    }

    private fun llenarFila(v: View, t: Tarea) {
        v.findViewById<TextView>(R.id.colaTitulo).text = t.titulo
        v.findViewById<TextView>(R.id.colaEstado).text = when (t.estado) {
            Estado.EN_ESPERA -> if (t.mensaje.isNotBlank()) t.mensaje else tr("En espera", "Waiting")
            Estado.DESCARGANDO -> tr("Descargando · ${t.mensaje}", "Downloading · ${t.mensaje}")
            Estado.PAUSADO -> if (t.progreso > 0) tr("En pausa · ${t.progreso}%", "Paused · ${t.progreso}%") else tr("En pausa", "Paused")
            Estado.LISTO -> tr("✓ Descargado", "✓ Downloaded")
            Estado.ERROR -> "✗ ${t.mensaje}"
            Estado.CANCELADO -> tr("Cancelada", "Cancelled")
        }
        val barra = v.findViewById<LinearProgressIndicator>(R.id.colaProgreso)
        barra.visibility = if (t.estado == Estado.DESCARGANDO || (t.estado == Estado.PAUSADO && t.progreso > 0)) View.VISIBLE else View.GONE
        val pausa = v.findViewById<ImageButton>(R.id.colaPausa)
        pausa.visibility = if (t.activa) View.VISIBLE else View.GONE
        val enPausa = t.estado == Estado.PAUSADO
        pausa.setImageResource(if (enPausa) R.drawable.ic_reanudar else R.drawable.ic_pausa)
        pausa.contentDescription = if (enPausa) tr("Reanudar", "Resume") else tr("Pausar", "Pause")
        pausa.setOnClickListener {
            if (enPausa) DescargaService.reanudar(this, t.id) else DescargaService.pausar(t.id)
        }
        barra.progress = t.progreso
        val reintentar = v.findViewById<ImageButton>(R.id.colaReintentar)
        reintentar.visibility =
            if (t.estado == Estado.ERROR || t.estado == Estado.CANCELADO) View.VISIBLE else View.GONE
        reintentar.setOnClickListener {
            Cola.reintentar(t.id)
            DescargaService.iniciar(this)
        }
        val cancelar = v.findViewById<ImageButton>(R.id.colaCancelar)
        cancelar.visibility = if (t.activa) View.VISIBLE else View.GONE
        cancelar.setOnClickListener { DescargaService.cancelar(t.id) }
        if (v.getTag(R.id.colaTitulo) == null) {
            v.setTag(R.id.colaTitulo, true)
            Efectos.rebote(reintentar)
            Efectos.rebote(pausa)
            Efectos.rebote(cancelar)
        }
        v.setOnClickListener(if (t.estado == Estado.LISTO) View.OnClickListener {
            navegacion.selectedItemId = R.id.nav_buscar
        } else null)
        v.isClickable = t.estado == Estado.LISTO
    }

    // ---------- Actualizar yt-dlp ----------

    /** Actualiza yt-dlp en silencio como máximo una vez al día */
    /** Número de versión de NeonFox instalado */
    private fun versionApp(): Long = try {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (e: Exception) { 0L }

    private fun actualizarSiToca() {
        val ultima = prefs.getLong("ultimaActualizacion", 0L)
        // Al instalar una versión nueva de NeonFox, el motor vuelve al que trae el APK: hay que actualizarlo
        val mismaVersion = prefs.getLong("motorVersionApp", -1L) == versionApp()
        if (mismaVersion && System.currentTimeMillis() - ultima < 24L * 60 * 60 * 1000) return
        if (Cola.hayActivas() || trabajoActualizacion?.isActive == true) return
        actualizarMotor(manual = false)
    }

    private fun actualizarMotor(manual: Boolean, forzar: Boolean = false) {
        if (trabajoActualizacion?.isActive == true) return
        if (Cola.hayActivas()) {
            if (manual) Toast.makeText(this, tr("Espera a que terminen las descargas.", "Wait for the downloads to finish."), Toast.LENGTH_SHORT).show()
            return
        }
        if (manual) opciones.mostrarEstadoMotor(tr("Actualizando…", "Updating…"))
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
                        tr("El motor ya está al día", "The engine is up to date") else tr("Motor actualizado", "Engine updated")
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                opciones.refrescarMotor()
                if (manual) Toast.makeText(this@MainActivity, tr("No se pudo actualizar", "Couldn't update"), Toast.LENGTH_SHORT).show()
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
