package com.felipe.descargador

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Estados de WhatsApp: muestra los estados que ya viste en WhatsApp (los guarda en una carpeta oculta)
 * y permite guardarlos en Descargas/NeonFox/Estados.
 */
class EstadosActivity : AppCompatActivity() {

    /** Un estado: foto o video */
    data class Estado(val nombre: String, val uri: Uri, val esVideo: Boolean, val fecha: Long)

    private enum class App(val paquete: String, val ruta: String, val clave: String) {
        WHATSAPP("com.whatsapp", "Android/media/com.whatsapp/WhatsApp/Media/.Statuses", "estadosWa"),
        BUSINESS("com.whatsapp.w4b", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses", "estadosWb")
    }

    private val prefs by lazy { getSharedPreferences("ajustes", Context.MODE_PRIVATE) }
    private var app = App.WHATSAPP
    private var estados: List<Estado> = emptyList()
    private val miniaturas = LruCache<String, Bitmap>(60)

    private lateinit var rejilla: GridView
    private lateinit var vacio: View
    private lateinit var vacioTitulo: TextView
    private lateinit var vacioTexto: TextView
    private lateinit var accion: MaterialButton

    /** Android 11+: la persona elige la carpeta de estados una vez y Android recuerda el permiso */
    private val elegirCarpeta = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) { }
        if (!uri.toString().contains(".Statuses", ignoreCase = true) &&
            !Uri.decode(uri.toString()).contains(".Statuses", ignoreCase = true)) {
            Toast.makeText(this, tr("Esa no es la carpeta de estados. Toca \"Usar esta carpeta\" sin moverte de la que se abre.",
                "That's not the statuses folder. Tap \"Use this folder\" without leaving the one that opens."), Toast.LENGTH_LONG).show()
        }
        prefs.edit().putString(app.clave, uri.toString()).apply()
        cargar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Tema.aplicarColor(this)
        super.onCreate(savedInstanceState)
        Idioma.actualizar(this)
        setContentView(R.layout.activity_estados)

        val barra = findViewById<MaterialToolbar>(R.id.barraEstados)
        barra.title = tr("Estados de WhatsApp", "WhatsApp statuses")
        barra.setNavigationOnClickListener { finish() }

        rejilla = findViewById(R.id.rejillaEstados)
        vacio = findViewById(R.id.vacioEstados)
        vacioTitulo = findViewById(R.id.vacioEstadosTitulo)
        vacioTexto = findViewById(R.id.vacioEstadosTexto)
        accion = findViewById(R.id.btnEstadosAccion)
        findViewById<TextView>(R.id.consejoEstados).text = tr(
            "Aquí aparecen los estados que ya viste en WhatsApp. Si falta alguno, ábrelo primero en WhatsApp.",
            "Statuses you've already viewed in WhatsApp show up here. If one is missing, open it in WhatsApp first."
        )

        val instaladoBusiness = instalado(App.BUSINESS.paquete)
        val chipBusiness = findViewById<Chip>(R.id.chipBusiness)
        chipBusiness.visibility = if (instaladoBusiness) View.VISIBLE else View.GONE
        if (!instalado(App.WHATSAPP.paquete) && instaladoBusiness) {
            app = App.BUSINESS
            chipBusiness.isChecked = true
        }
        findViewById<Chip>(R.id.chipWhatsapp).setOnCheckedChangeListener { _, si -> if (si) { app = App.WHATSAPP; cargar() } }
        chipBusiness.setOnCheckedChangeListener { _, si -> if (si) { app = App.BUSINESS; cargar() } }

        rejilla.adapter = adaptador
        rejilla.setOnItemClickListener { _, _, i, _ -> ver(estados[i]) }
    }

    override fun onResume() {
        super.onResume()
        cargar()
    }

    private fun instalado(paquete: String) = try {
        packageManager.getPackageInfo(paquete, 0); true
    } catch (e: Exception) { false }

    // ---------- Leer la carpeta de estados ----------

    private fun cargar() {
        lifecycleScope.launch {
            val resultado = withContext(Dispatchers.IO) { leer() }
            if (resultado == null) {
                mostrarVacio(
                    tr("Falta un permiso", "One permission needed"),
                    tr("Android pide que elijas la carpeta de estados una sola vez. Se abrirá ya en el lugar correcto: solo toca \"Usar esta carpeta\" y \"Permitir\".",
                        "Android asks you to choose the statuses folder just once. It will open in the right place: just tap \"Use this folder\" and \"Allow\"."),
                    tr("Dar acceso", "Give access")
                ) { pedirCarpeta() }
                return@launch
            }
            estados = resultado
            if (estados.isEmpty()) {
                mostrarVacio(
                    tr("No hay estados todavía", "No statuses yet"),
                    tr("Abre WhatsApp, mira algunos estados y vuelve aquí.", "Open WhatsApp, watch some statuses and come back here."),
                    tr("Abrir WhatsApp", "Open WhatsApp")
                ) {
                    packageManager.getLaunchIntentForPackage(app.paquete)?.let { startActivity(it) }
                        ?: Toast.makeText(this@EstadosActivity, tr("WhatsApp no está instalado.", "WhatsApp isn't installed."), Toast.LENGTH_SHORT).show()
                }
            } else {
                vacio.visibility = View.GONE
                rejilla.visibility = View.VISIBLE
            }
            adaptador.notifyDataSetChanged()
        }
    }

    private fun mostrarVacio(titulo: String, texto: String, boton: String, alTocar: () -> Unit) {
        rejilla.visibility = View.GONE
        vacio.visibility = View.VISIBLE
        vacioTitulo.text = titulo
        vacioTexto.text = texto
        accion.text = boton
        accion.setOnClickListener { alTocar() }
        estados = emptyList()
        adaptador.notifyDataSetChanged()
    }

    private fun pedirCarpeta() {
        val inicial = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:${app.ruta}"
        )
        try { elegirCarpeta.launch(inicial) } catch (e: Exception) {
            Toast.makeText(this, tr("No pude abrir el selector de carpetas.", "Couldn't open the folder picker."), Toast.LENGTH_SHORT).show()
        }
    }

    /** null = falta permiso; lista vacía = no hay estados */
    private fun leer(): List<Estado>? {
        val lista = if (Build.VERSION.SDK_INT >= 30) leerConPermiso() ?: return null else leerDirecto()
        return lista.sortedByDescending { it.fecha }
    }

    private fun esFoto(n: String) = n.endsWith(".jpg", true) || n.endsWith(".jpeg", true) || n.endsWith(".png", true) || n.endsWith(".webp", true)
    private fun esVideo(n: String) = n.endsWith(".mp4", true) || n.endsWith(".3gp", true) || n.endsWith(".mkv", true)

    /** Android 10 o anterior: se lee la carpeta directamente */
    private fun leerDirecto(): List<Estado> {
        val raiz = Environment.getExternalStorageDirectory()
        val carpetas = listOf(
            File(raiz, app.ruta),
            File(raiz, if (app == App.WHATSAPP) "WhatsApp/Media/.Statuses" else "WhatsApp Business/Media/.Statuses")
        )
        return carpetas.flatMap { c -> c.listFiles()?.toList() ?: emptyList() }
            .filter { it.isFile && (esFoto(it.name) || esVideo(it.name)) }
            .map { Estado(it.name, Uri.fromFile(it), esVideo(it.name), it.lastModified()) }
    }

    /** Android 11+: se lee con el permiso de carpeta que dio la persona */
    private fun leerConPermiso(): List<Estado>? {
        val texto = prefs.getString(app.clave, null) ?: return null
        val arbol = Uri.parse(texto)
        if (contentResolver.persistedUriPermissions.none { it.uri == arbol && it.isReadPermission }) return null
        val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, DocumentsContract.getTreeDocumentId(arbol))
        val lista = mutableListOf<Estado>()
        try {
            contentResolver.query(
                hijos,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ), null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val nombre = c.getString(1) ?: continue
                    if (!esFoto(nombre) && !esVideo(nombre)) continue
                    lista.add(Estado(nombre, DocumentsContract.buildDocumentUriUsingTree(arbol, id), esVideo(nombre), c.getLong(2)))
                }
            }
        } catch (e: Exception) {
            return null
        }
        return lista
    }

    // ---------- Ver y guardar ----------

    private fun ver(e: Estado) {
        try {
            val uri = if (e.uri.scheme == "file")
                androidx.core.content.FileProvider.getUriForFile(this, "$packageName.archivos", File(e.uri.path!!))
            else e.uri
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (e.esVideo) "video/*" else "image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (ex: Exception) {
            Toast.makeText(this, tr("No hay una app para abrirlo.", "No app can open it."), Toast.LENGTH_SHORT).show()
        }
    }

    private fun guardar(e: Estado) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val destino = Archivos.carpetaEstados.apply { mkdirs() }
                    val archivo = File(destino, e.nombre)
                    contentResolver.openInputStream(e.uri)?.use { entrada ->
                        archivo.outputStream().use { entrada.copyTo(it) }
                    } ?: return@withContext false
                    MediaScannerConnection.scanFile(this@EstadosActivity, arrayOf(archivo.absolutePath), null, null)
                    true
                } catch (ex: Exception) { false }
            }
            Toast.makeText(
                this@EstadosActivity,
                if (ok) tr("Guardado en Descargas/NeonFox/Estados", "Saved to Download/NeonFox/Estados")
                else tr("No se pudo guardar.", "Couldn't save it."),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun miniatura(e: Estado, vista: ImageView) {
        val clave = e.uri.toString()
        vista.tag = clave
        miniaturas.get(clave)?.let { vista.setImageBitmap(it); return }
        vista.setImageDrawable(null)
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    if (e.esVideo) {
                        MediaMetadataRetriever().run {
                            setDataSource(this@EstadosActivity, e.uri)
                            val f = getFrameAtTime(500_000)
                            release(); f
                        }?.let { Bitmap.createScaledBitmap(it, 240, (240f * it.height / it.width).toInt().coerceAtLeast(1), true) }
                    } else {
                        val op = BitmapFactory.Options().apply { inSampleSize = 4 }
                        contentResolver.openInputStream(e.uri)?.use { BitmapFactory.decodeStream(it, null, op) }
                    }
                } catch (ex: Exception) { null }
            } ?: return@launch
            miniaturas.put(clave, bmp)
            if (vista.tag == clave) vista.setImageBitmap(bmp)
        }
    }

    private val adaptador = object : BaseAdapter() {
        override fun getCount() = estados.size
        override fun getItem(p: Int) = estados[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: layoutInflater.inflate(R.layout.item_estado, parent, false)
            val e = estados[p]
            miniatura(e, v.findViewById(R.id.estadoMini))
            v.findViewById<View>(R.id.estadoEsVideo).visibility = if (e.esVideo) View.VISIBLE else View.GONE
            v.findViewById<ImageButton>(R.id.estadoGuardar).apply {
                contentDescription = tr("Guardar", "Save")
                setOnClickListener { guardar(e) }
            }
            return v
        }
    }
}
