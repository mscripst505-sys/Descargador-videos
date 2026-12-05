package com.felipe.descargador

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Íconos para los recuadros de Inicio.
 * No se incluye ningún logo dentro de NeonFox: se usa el ícono de la app instalada en el celular
 * o el ícono que el propio sitio publica (el mismo que muestra el navegador en sus pestañas).
 */
object Iconos {

    private const val TAMANO = 96

    fun dominio(url: String): String =
        url.substringAfter("://").substringBefore("/").substringBefore("?").substringBefore(":")
            .lowercase().removePrefix("www.").removePrefix("m.")

    /** Direcciones de íconos que declara una página, de la mejor (más grande) a la peor */
    fun buscarEnHtml(html: String, base: String): List<String> {
        val etiquetas = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }
        fun atributo(etiqueta: String, nombre: String) =
            Regex("\\b$nombre\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(etiqueta)?.groupValues?.get(1)
        val encontrados = etiquetas.mapNotNull { e ->
            val rel = atributo(e, "rel")?.lowercase() ?: return@mapNotNull null
            val href = atributo(e, "href") ?: return@mapNotNull null
            val prioridad = when {
                "apple-touch-icon" in rel -> 0
                rel.split(" ").contains("icon") -> 1
                else -> return@mapNotNull null
            }
            if (href.endsWith(".svg", ignoreCase = true)) return@mapNotNull null // Android no las abre
            prioridad to resolver(base, href.replace("&amp;", "&"))
        }.sortedBy { it.first }.mapNotNull { it.second }.toList()
        return encontrados.distinct()
    }

    private fun resolver(base: String, href: String): String? = try {
        URL(URL(base), href).toString()
    } catch (e: Exception) { null }

    private fun archivo(ctx: Context, dominio: String) =
        File(File(ctx.filesDir, "iconos").apply { mkdirs() }, dominio.replace(Regex("[^a-z0-9.-]"), "_") + ".png")

    /** Ícono ya guardado de antes (rápido, sin internet) */
    fun guardado(ctx: Context, url: String): Drawable? {
        val f = archivo(ctx, dominio(url))
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.path) ?: return null
        return BitmapDrawable(ctx.resources, bmp)
    }

    /** Descarga el ícono del sitio y lo guarda. Llamar fuera del hilo principal */
    fun descargar(ctx: Context, url: String): Drawable? {
        val dom = dominio(url)
        val inicio = "https://$dom/"
        val candidatos = mutableListOf<String>()
        leerTexto(inicio)?.let { candidatos += buscarEnHtml(it, inicio) }
        candidatos += "https://$dom/apple-touch-icon.png"
        candidatos += "https://$dom/favicon.ico"
        for (c in candidatos.distinct().take(5)) {
            val bmp = leerImagen(c) ?: continue
            val chico = Bitmap.createScaledBitmap(bmp, TAMANO, TAMANO, true)
            try { archivo(ctx, dom).outputStream().use { chico.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) { }
            return BitmapDrawable(ctx.resources, chico)
        }
        return null
    }

    /** Mientras no hay ícono: un círculo de color con la inicial del nombre */
    fun inicial(ctx: Context, nombre: String): Drawable {
        val bmp = Bitmap.createBitmap(TAMANO, TAMANO, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val tonos = intArrayOf(0xFF7C4DFF.toInt(), 0xFF1E88E5.toInt(), 0xFF00897B.toInt(), 0xFFF4511E.toInt(),
            0xFFD81B60.toInt(), 0xFF43A047.toInt(), 0xFFFB8C00.toInt(), 0xFF5E35B1.toInt())
        val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tonos[Math.floorMod(nombre.lowercase().hashCode(), tonos.size)] }
        c.drawCircle(TAMANO / 2f, TAMANO / 2f, TAMANO / 2f, fondo)
        val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = TAMANO * 0.55f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val y = TAMANO / 2f - (letra.descent() + letra.ascent()) / 2
        c.drawText(nombre.trim().take(1).uppercase().ifEmpty { "?" }, TAMANO / 2f, y, letra)
        return BitmapDrawable(ctx.resources, bmp)
    }

    private fun abrir(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) NeonFox")
        }

    private fun leerTexto(url: String): String? = try {
        val con = abrir(url)
        val t = if (con.responseCode in 200..299)
            con.inputStream.bufferedReader().use { r ->
                // Basta con el principio de la página: ahí está el <head> con los íconos
                val sb = StringBuilder()
                val buf = CharArray(8192)
                while (sb.length < 200_000) {
                    val n = r.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                    if (sb.contains("</head>", ignoreCase = true)) break
                }
                sb.toString()
            }
        else null
        con.disconnect(); t
    } catch (e: Exception) { null }

    private fun leerImagen(url: String): Bitmap? = try {
        val con = abrir(url)
        val bmp = if (con.responseCode in 200..299) con.inputStream.use { BitmapFactory.decodeStream(it) } else null
        con.disconnect()
        bmp?.takeIf { it.width >= 16 && it.height >= 16 }
    } catch (e: Exception) { null }
}
