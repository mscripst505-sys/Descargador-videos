package com.felipe.descargador

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale

object Archivos {

    private val descargasSistema: File
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    /** Descargas/NeonFox/Videos y Descargas/NeonFox/Música */
    val carpetaVideos: File get() = File(descargasSistema, "NeonFox/Videos")
    val carpetaMusica: File get() = File(descargasSistema, "NeonFox/Música")
    /** Carpetas de versiones anteriores (se siguen leyendo para no perder el historial) */
    private val carpetasViejas: List<File>
        get() = listOf(
            File(descargasSistema, "Kitsu/Videos"),
            File(descargasSistema, "Kitsu/Música"),
            File(descargasSistema, "Descargador")
        )
    /** Estados de WhatsApp que guardaste */
    val carpetaEstados: File get() = File(descargasSistema, "NeonFox/Estados")
    val carpetas: List<File> get() = listOf(carpetaVideos, carpetaMusica, carpetaEstados) + carpetasViejas

    fun carpetaPara(soloAudio: Boolean): File = if (soloAudio) carpetaMusica else carpetaVideos

    fun carpetaMiniaturas(ctx: Context): File =
        File(ctx.filesDir, "miniaturas").apply { mkdirs() }

    private val extImagen = setOf("jpg", "jpeg", "png", "webp", "image")

    fun esImagen(f: File) = f.extension.lowercase() in extImagen

    fun esAudio(f: File) = f.extension.lowercase() in setOf("mp3", "m4a", "opus", "ogg", "aac", "wav", "flac")

    /** Archivos temporales que deja una descarga incompleta */
    fun esTemporal(f: File): Boolean {
        val n = f.name
        return n.endsWith(".part") || n.endsWith(".ytdl") || n.contains(".part-Frag") ||
            Regex("\\.f\\d+\\.\\w+$").containsMatchIn(n) || n.endsWith(".temp")
    }

    private val extMedia = setOf(
        "mp4", "mkv", "webm", "mov", "m4v", "3gp", "avi", "flv",
        "mp3", "m4a", "opus", "ogg", "aac", "wav", "flac"
    )

    fun esMedia(f: File) = f.extension.lowercase() in extMedia

    fun descargas(): List<File> =
        carpetas.flatMap { it.listFiles()?.toList() ?: emptyList() }
            .filter { it.isFile && !it.name.startsWith(".") && !esTemporal(it) && esMedia(it) }
            .sortedByDescending { it.lastModified() }

    /** Carpeta oculta donde se descarga cada tarea; así varias descargas a la vez no se mezclan y se pueden reanudar */
    fun carpetaTemporal(id: String, soloAudio: Boolean): File = File(carpetaPara(soloAudio), ".neonfox-$id")

    fun borrarTemporal(id: String) {
        listOf(true, false).forEach { carpetaTemporal(id, it).deleteRecursively() }
    }

    /** Borra restos de descargas viejas; conserva las carpetas de las tareas que siguen pendientes o en pausa */
    fun limpiarTemporales(conservar: Set<String> = emptySet()) {
        carpetas.forEach { c ->
            c.listFiles()?.forEach { f ->
                when {
                    f.isFile && esTemporal(f) -> f.delete()
                    f.isDirectory && f.name.startsWith(".neonfox-") &&
                        f.name.removePrefix(".neonfox-") !in conservar -> f.deleteRecursively()
                }
            }
        }
    }

    /** Quita la extensión y el código [id] del nombre */
    fun nombreBonito(f: File): String =
        f.nameWithoutExtension.replace(Regex("\\s*\\[[^\\]]+\\]$"), "")

    fun tamano(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
        bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        else -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }

    fun tipo(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase())
            ?: if (esAudio(f)) "audio/*" else "video/*"

    private fun archivoMiniatura(ctx: Context, f: File): File? =
        carpetaMiniaturas(ctx).listFiles()
            ?.firstOrNull { it.nameWithoutExtension == f.nameWithoutExtension }

    fun borrarMiniatura(ctx: Context, f: File) {
        archivoMiniatura(ctx, f)?.delete()
    }

    /** Miniatura del sitio original; si no hay, un cuadro del propio video */
    fun miniatura(ctx: Context, f: File, ancho: Int = 320): Bitmap? {
        try {
            val img = archivoMiniatura(ctx, f)
            if (img != null) {
                val op = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(img.absolutePath, op)
                var muestra = 1
                while (op.outWidth / (muestra * 2) >= ancho) muestra *= 2
                val bmp = BitmapFactory.decodeFile(
                    img.absolutePath, BitmapFactory.Options().apply { inSampleSize = muestra }
                )
                if (bmp != null) return bmp
            }
            if (esAudio(f)) return null
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(f.absolutePath)
                val cuadro = r.getFrameAtTime(1_000_000) ?: return null
                val alto = (cuadro.height * ancho.toFloat() / cuadro.width).toInt().coerceAtLeast(1)
                return Bitmap.createScaledBitmap(cuadro, ancho, alto, true)
            } finally {
                try { r.release() } catch (e: Exception) { }
            }
        } catch (e: Exception) {
            return null
        }
    }
}
