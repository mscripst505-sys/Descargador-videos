package com.felipe.descargador

/** Utilidades para encontrar y mostrar enlaces */
object Enlaces {

    private val patron = Regex("https?://[^\\s<>\"']+")

    /** Todos los enlaces distintos que haya en un texto, en orden */
    fun extraer(texto: String?): List<String> {
        if (texto.isNullOrBlank()) return emptyList()
        return patron.findAll(texto)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '!', '?') }
            .filter { it.length > 10 }
            .distinct()
            .toList()
    }

    /** ¿El enlace parece una lista de reproducción, álbum o canal? */
    fun esLista(url: String) =
        Regex("list=|/playlist|/sets/|/album|/channel/|/@[^/]+/videos", RegexOption.IGNORE_CASE).containsMatchIn(url)

    /**
     * Convierte lo que escribe la persona ("pinterest.com", "https://x.com/…") en una dirección válida.
     * Devuelve null si no parece un sitio web.
     */
    fun normalizarSitio(texto: String?): String? {
        val t = texto?.trim()?.replace(" ", "") ?: return null
        if (t.isEmpty()) return null
        val conProtocolo = if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(t)) t else "https://$t"
        val dominio = conProtocolo.substringAfter("://").substringBefore("/").substringBefore("?")
        if (!Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:\\d+)?$").matches(dominio)) return null
        return conProtocolo
    }

    /** Versión corta y legible de un enlace: "youtube.com/watch?v=abc…" */
    fun corto(url: String, max: Int = 45): String {
        val sinProtocolo = url.substringAfter("://").removePrefix("www.").removePrefix("m.")
        return if (sinProtocolo.length > max) sinProtocolo.take(max - 1) + "…" else sinProtocolo
    }
}
