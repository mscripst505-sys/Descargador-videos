package com.felipe.descargador

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.os.Environment
import android.os.StatFs
import android.widget.Button
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.Calendar
import java.util.Date

/** Pestaña "Buscar": historial con búsqueda por nombre y fecha */
class HistorialSeccion(
    private val act: AppCompatActivity,
    raiz: View,
    private val alIrAInicio: () -> Unit = {}
) {

    private val lista: ListView = raiz.findViewById(R.id.lista)
    private val resumen: TextView = raiz.findViewById(R.id.resumen)
    private val vacio: View = raiz.findViewById(R.id.vacio)
    private val vacioTitulo: TextView = raiz.findViewById(R.id.vacioTitulo)
    private val vacioTexto: TextView = raiz.findViewById(R.id.vacioTexto)
    private val statArchivos: TextView = raiz.findViewById(R.id.statArchivos)
    private val statOcupan: TextView = raiz.findViewById(R.id.statOcupan)
    private val statLibre: TextView = raiz.findViewById(R.id.statLibre)
    private val busqueda: EditText = raiz.findViewById(R.id.busqueda)
    private val filtros: ChipGroup = raiz.findViewById(R.id.filtros)
    private val filtrosTipo: ChipGroup = raiz.findViewById(R.id.filtrosTipo)
    private val btnOrdenar: Button = raiz.findViewById(R.id.btnOrdenar)
    private val barraSeleccion: View = raiz.findViewById(R.id.barraSeleccion)
    private val cuentaSeleccion: TextView = raiz.findViewById(R.id.cuentaSeleccion)
    private val prefs = act.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)

    /** Rutas de los archivos marcados en modo selección */
    private val seleccion = mutableSetOf<String>()
    private val seleccionando get() = seleccion.isNotEmpty()

    private val ordenes = listOf(tr("Más recientes", "Newest"), tr("Más antiguos", "Oldest"), tr("Más pesados", "Largest"),
        tr("Más ligeros", "Smallest"), tr("Nombre (A-Z)", "Name (A-Z)"))
    private val textosBoton = listOf(tr("Recientes ▾", "Newest ▾"), tr("Antiguos ▾", "Oldest ▾"), tr("Pesados ▾", "Largest ▾"),
        tr("Ligeros ▾", "Smallest ▾"), "A-Z ▾")
    private var orden = prefs.getInt("orden", 0).coerceIn(0, 4)

    private var todos: List<File> = emptyList()
    private var archivos: List<File> = emptyList()

    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val sinMiniatura = mutableSetOf<String>()

    fun recargar() {
        todos = Archivos.descargas()
        filtrar()
    }

    private fun sinAcentos(s: String) =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    private fun desde(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return when (filtros.checkedChipId) {
            R.id.chipHoy -> c.timeInMillis
            R.id.chipSemana -> c.apply { add(Calendar.DAY_OF_YEAR, -6) }.timeInMillis
            R.id.chipMes -> c.apply { add(Calendar.DAY_OF_YEAR, -29) }.timeInMillis
            else -> 0L
        }
    }

    private fun filtrar() {
        val texto = sinAcentos(busqueda.text?.toString()?.trim() ?: "")
        val limite = desde()
        val tipo = filtrosTipo.checkedChipId
        val filtrados = todos.filter { f ->
            f.lastModified() >= limite &&
                (tipo != R.id.chipVideos || !Archivos.esAudio(f)) &&
                (tipo != R.id.chipMusica || Archivos.esAudio(f)) &&
                (texto.isEmpty() || sinAcentos(Archivos.nombreBonito(f)).contains(texto))
        }
        archivos = when (orden) {
            1 -> filtrados.sortedBy { it.lastModified() }
            2 -> filtrados.sortedByDescending { it.length() }
            3 -> filtrados.sortedBy { it.length() }
            4 -> filtrados.sortedBy { sinAcentos(Archivos.nombreBonito(it)) }
            else -> filtrados.sortedByDescending { it.lastModified() }
        }
        seleccion.retainAll(archivos.map { it.absolutePath }.toSet())
        actualizarBarra()
        val total = archivos.sumOf { it.length() }
        val n = archivos.size
        // Tarjeta de estadísticas (todas las descargas)
        statArchivos.text = todos.size.toString()
        statOcupan.text = Archivos.tamano(todos.sumOf { it.length() })
        statLibre.text = espacioLibre()
        val filtrando = n != todos.size
        resumen.text = when {
            todos.isEmpty() -> ""
            n == 0 -> tr("Sin resultados", "No results")
            filtrando -> tr("Mostrando $n de ${todos.size} · ${Archivos.tamano(total)}", "Showing $n of ${todos.size} · ${Archivos.tamano(total)}")
            n == 1 -> tr("1 archivo", "1 file")
            else -> tr("$n archivos", "$n files")
        }
        if (todos.isEmpty()) {
            vacioTitulo.text = tr("Aquí aparecerán tus descargas", "Your downloads will show up here")
            vacioTexto.text = tr("Pega un enlace en Inicio y NeonFox se encarga del resto.", "Paste a link on Home and NeonFox takes care of the rest.")
        } else {
            vacioTitulo.text = tr("Sin resultados", "No results")
            vacioTexto.text = tr("Prueba con otro nombre o cambia el filtro de fecha.", "Try another name or change the date filter.")
        }
        vacio.visibility = if (n == 0) View.VISIBLE else View.GONE
        lista.visibility = if (n == 0) View.GONE else View.VISIBLE
        adaptador.notifyDataSetChanged()
    }

    private fun uriDe(f: File): Uri = FileProvider.getUriForFile(act, "${act.packageName}.archivos", f)

    /** Abre en el reproductor de NeonFox. La música se reproduce en lista, desde la canción tocada. */
    private fun abrir(f: File) {
        if (Archivos.esAudio(f)) {
            val musica = archivos.filter { Archivos.esAudio(it) }
            ReproductorActivity.abrir(act, musica, musica.indexOf(f).coerceAtLeast(0))
        } else {
            ReproductorActivity.abrir(act, listOf(f), 0)
        }
    }

    private fun abrirFuera(f: File) {
        try {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uriDe(f), Archivos.tipo(f))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            act.startActivity(Intent.createChooser(intent, tr("Abrir con", "Open with")))
        } catch (e: Exception) {
            Toast.makeText(act, tr("No se pudo abrir el archivo", "Couldn't open the file"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun compartir(f: File) {
        try {
            val intent = Intent(Intent.ACTION_SEND)
                .setType(Archivos.tipo(f))
                .putExtra(Intent.EXTRA_STREAM, uriDe(f))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            act.startActivity(Intent.createChooser(intent, tr("Compartir con", "Share with")))
        } catch (e: Exception) {
            Toast.makeText(act, tr("No se pudo compartir el archivo", "Couldn't share the file"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmarBorrado(f: File) {
        AlertDialog.Builder(act)
            .setTitle(tr("¿Eliminar este archivo?", "Delete this file?"))
            .setMessage(Archivos.nombreBonito(f))
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .setPositiveButton(tr("Eliminar", "Delete")) { _, _ ->
                if (f.delete()) {
                    Archivos.borrarMiniatura(act, f)
                    cache.remove(f.absolutePath)
                    MediaScannerConnection.scanFile(act, arrayOf(f.absolutePath), null, null)
                    Toast.makeText(act, tr("Archivo eliminado", "File deleted"), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        act, tr("No se pudo eliminar. Bórralo desde tu galería o tus archivos.", "Couldn't delete it. Remove it from your gallery or file manager."),
                        Toast.LENGTH_LONG
                    ).show()
                }
                recargar()
            }
            .show()
    }

    private fun ponerMiniatura(img: ImageView, f: File) {
        val clave = f.absolutePath
        img.tag = clave
        val guardada = cache.get(clave)
        if (guardada != null) {
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            img.setImageBitmap(guardada)
            return
        }
        img.scaleType = ImageView.ScaleType.CENTER
        img.setImageResource(
            if (Archivos.esAudio(f)) android.R.drawable.ic_lock_silent_mode_off
            else android.R.drawable.ic_media_play
        )
        if (clave in sinMiniatura) return
        act.lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) { Archivos.miniatura(act, f) }
            if (bmp == null) { sinMiniatura.add(clave); return@launch }
            cache.put(clave, bmp)
            if (img.tag == clave) {
                img.scaleType = ImageView.ScaleType.CENTER_CROP
                img.setImageBitmap(bmp)
            }
        }
    }

    // ---------- Orden ----------

    private fun elegirOrden() {
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("Ordenar por", "Sort by"))
            .setSingleChoiceItems(ordenes.toTypedArray(), orden) { d, i ->
                orden = i
                prefs.edit().putInt("orden", i).apply()
                btnOrdenar.text = textosBoton[i]
                filtrar()
                d.dismiss()
            }
            .show()
    }

    private fun espacioLibre(): String = try {
        val st = StatFs(Environment.getExternalStorageDirectory().path)
        Archivos.tamano(st.availableBytes)
    } catch (e: Exception) { "—" }

    // ---------- Selección múltiple ----------

    private fun alternar(f: File) {
        val k = f.absolutePath
        if (!seleccion.remove(k)) seleccion.add(k)
        actualizarBarra()
        adaptador.notifyDataSetChanged()
    }

    private fun salirDeSeleccion() {
        seleccion.clear()
        actualizarBarra()
        adaptador.notifyDataSetChanged()
    }

    /** Para que el botón "atrás" salga del modo selección */
    fun manejarAtras(): Boolean {
        if (!seleccionando) return false
        salirDeSeleccion()
        return true
    }

    private fun actualizarBarra() {
        barraSeleccion.visibility = if (seleccionando) View.VISIBLE else View.GONE
        val n = seleccion.size
        val peso = archivos.filter { it.absolutePath in seleccion }.sumOf { it.length() }
        cuentaSeleccion.text = (if (n == 1) tr("1 seleccionado", "1 selected") else tr("$n seleccionados", "$n selected")) +
            " · ${Archivos.tamano(peso)}"
    }

    private fun seleccionados(): List<File> = archivos.filter { it.absolutePath in seleccion }

    private fun compartirVarios() {
        val lista = seleccionados()
        if (lista.isEmpty()) return
        try {
            val uris = ArrayList(lista.map { uriDe(it) })
            val tipo = if (lista.all { Archivos.esAudio(it) }) "audio/*"
            else if (lista.none { Archivos.esAudio(it) }) "video/*" else "*/*"
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType(tipo)
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            act.startActivity(Intent.createChooser(intent, tr("Compartir ${lista.size} archivos", "Share ${lista.size} files")))
        } catch (e: Exception) {
            Toast.makeText(act, tr("No se pudieron compartir", "Couldn't share them"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun borrarVarios() {
        val lista = seleccionados()
        if (lista.isEmpty()) return
        val peso = Archivos.tamano(lista.sumOf { it.length() })
        MaterialAlertDialogBuilder(act)
            .setTitle(tr("¿Eliminar ${lista.size} archivos?", "Delete ${lista.size} files?"))
            .setMessage(tr("Se liberarán $peso. Esta acción no se puede deshacer.", "This frees up $peso. This can't be undone."))
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .setPositiveButton(tr("Eliminar", "Delete")) { _, _ ->
                var fallidos = 0
                lista.forEach { f ->
                    if (f.delete()) {
                        Archivos.borrarMiniatura(act, f)
                        cache.remove(f.absolutePath)
                    } else fallidos++
                }
                MediaScannerConnection.scanFile(act, lista.map { it.absolutePath }.toTypedArray(), null, null)
                Toast.makeText(
                    act,
                    if (fallidos == 0) tr("Archivos eliminados", "Files deleted") else tr("No se pudieron eliminar $fallidos", "Couldn't delete $fallidos"),
                    Toast.LENGTH_SHORT
                ).show()
                seleccion.clear()
                recargar()
            }
            .show()
    }

    private val adaptador = object : BaseAdapter() {
        override fun getCount() = archivos.size
        override fun getItem(position: Int) = archivos[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: LayoutInflater.from(parent.context)
                .inflate(R.layout.item_descarga, parent, false).also { Efectos.aplicarATodo(it) }
            val f = archivos[position]
            val fecha = DateFormat.format("dd/MM/yyyy HH:mm", Date(f.lastModified()))
            v.findViewById<TextView>(R.id.nombre).text = Archivos.nombreBonito(f)
            v.findViewById<TextView>(R.id.detalle).text =
                "${Archivos.tamano(f.length())}\n$fecha"
            v.findViewById<TextView>(R.id.tipo).text = f.extension.uppercase()
            ponerMiniatura(v.findViewById(R.id.miniatura), f)
            val marcado = f.absolutePath in seleccion
            val tarjeta = v as com.google.android.material.card.MaterialCardView
            tarjeta.setCardBackgroundColor(
                MaterialColors.getColor(
                    v,
                    if (marcado) com.google.android.material.R.attr.colorPrimaryContainer
                    else com.google.android.material.R.attr.colorSurfaceContainerHigh
                )
            )
            v.findViewById<View>(R.id.marca).visibility = if (marcado) View.VISIBLE else View.GONE
            v.findViewById<View>(R.id.acciones).visibility = if (seleccionando) View.GONE else View.VISIBLE
            v.findViewById<ImageButton>(R.id.compartir).setOnClickListener { compartir(f) }
            v.findViewById<ImageButton>(R.id.borrar).setOnClickListener { confirmarBorrado(f) }
            return v
        }
    }

    init {
        lista.adapter = adaptador
        lista.setOnItemClickListener { _, _, pos, _ ->
            if (seleccionando) alternar(archivos[pos]) else abrir(archivos[pos])
        }
        lista.setOnItemLongClickListener { vista, _, pos, _ ->
            vista.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            alternar(archivos[pos])
            true
        }
        btnOrdenar.text = textosBoton[orden]
        btnOrdenar.setOnClickListener { elegirOrden() }
        raiz.findViewById<ImageButton>(R.id.selTodo).setOnClickListener {
            if (seleccion.size == archivos.size) seleccion.clear()
            else seleccion.addAll(archivos.map { it.absolutePath })
            actualizarBarra(); adaptador.notifyDataSetChanged()
        }
        raiz.findViewById<ImageButton>(R.id.selCompartir).setOnClickListener { compartirVarios() }
        raiz.findViewById<ImageButton>(R.id.selBorrar).setOnClickListener { borrarVarios() }
        raiz.findViewById<ImageButton>(R.id.selCerrar).setOnClickListener { salirDeSeleccion() }
        raiz.findViewById<Button>(R.id.btnIrDescargar).setOnClickListener { alIrAInicio() }
        Efectos.aplicarATodo(vacio)
        Efectos.aplicarATodo(barraSeleccion)
        Efectos.rebote(btnOrdenar)
        busqueda.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = filtrar()
        })
        filtrosTipo.setOnCheckedStateChangeListener { grupo, _ ->
            if (Efectos.activo) grupo.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            filtrar()
        }
        filtros.setOnCheckedStateChangeListener { grupo, _ ->
            grupo.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            filtrar()
        }
    }
}
