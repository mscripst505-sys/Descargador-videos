package com.felipe.descargador

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import java.io.File

/** Reproductor de NeonFox: videos a pantalla completa y música (que sigue sonando en segundo plano) */
class ReproductorActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_RUTAS = "rutas"
        private const val EXTRA_INDICE = "indice"

        fun abrir(ctx: Context, archivos: List<File>, inicio: Int) {
            ctx.startActivity(
                Intent(ctx, ReproductorActivity::class.java)
                    .putExtra(EXTRA_RUTAS, archivos.map { it.absolutePath }.toTypedArray())
                    .putExtra(EXTRA_INDICE, inicio)
            )
        }
    }

    private lateinit var vista: PlayerView
    private lateinit var titulo: TextView
    private var futuro: ListenableFuture<MediaController>? = null
    private var controlador: MediaController? = null
    private var pendiente: Intent? = null

    private val oyente = object : Player.Listener {
        override fun onMediaMetadataChanged(m: MediaMetadata) {
            titulo.text = m.title ?: ""
            ajustarPantalla()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Idioma.actualizar(this)
        setContentView(R.layout.activity_reproductor)
        vista = findViewById(R.id.reproductor)
        titulo = findViewById(R.id.tituloReproductor)
        vista.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            titulo.visibility = v
        })
        pendiente = if (savedInstanceState == null) intent else null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendiente = intent
        controlador?.let { cargar(it) }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, ReproductorService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        futuro = f
        f.addListener({
            val c = try { f.get() } catch (e: Exception) { null } ?: return@addListener
            controlador = c
            vista.player = c
            c.addListener(oyente)
            cargar(c)
            titulo.text = c.mediaMetadata.title ?: ""
            ajustarPantalla()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun cargar(c: MediaController) {
        val i = pendiente ?: return
        pendiente = null
        val rutas = i.getStringArrayExtra(EXTRA_RUTAS) ?: return
        val items = rutas.map { ruta ->
            val f = File(ruta)
            MediaItem.Builder()
                .setUri(Uri.fromFile(f))
                .setMediaId(ruta)
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(Archivos.nombreBonito(f)).build()
                )
                .build()
        }
        c.setMediaItems(items, i.getIntExtra(EXTRA_INDICE, 0).coerceIn(0, items.size - 1), 0L)
        c.prepare()
        c.play()
    }

    private fun esAudioActual(): Boolean {
        val ruta = controlador?.currentMediaItem?.mediaId ?: return false
        return Archivos.esAudio(File(ruta))
    }

    /** Video: pantalla completa e inmersiva. Música: portada con barras visibles. */
    private fun ajustarPantalla() {
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        if (esAudioActual()) {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
            vista.controllerShowTimeoutMs = 0
            vista.showController()
        } else {
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            vista.controllerShowTimeoutMs = 3000
        }
    }

    override fun onStop() {
        // Los videos se pausan al salir; la música sigue sonando
        if (!esAudioActual()) controlador?.pause()
        controlador?.removeListener(oyente)
        vista.player = null
        futuro?.let { MediaController.releaseFuture(it) }
        futuro = null
        controlador = null
        super.onStop()
    }
}
