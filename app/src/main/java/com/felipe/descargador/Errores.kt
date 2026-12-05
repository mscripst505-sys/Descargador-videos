package com.felipe.descargador

/** Convierte los errores técnicos del motor en mensajes claros en español */
object Errores {

    private val reglas: List<Pair<List<String>, String>> = listOf(
        listOf("Unsupported URL") to "Este sitio o enlace no es compatible.",
        listOf("Private video", "This video is private") to "Este video es privado.",
        listOf("Sign in to confirm your age", "age-restricted", "age restricted") to
            "El video tiene restricción de edad y no se puede descargar.",
        listOf("members-only", "Join this channel") to "El video es solo para miembros del canal.",
        listOf("Video unavailable", "This video is unavailable", "has been removed", "404: Not Found") to
            "El video ya no está disponible.",
        listOf("live event will begin", "Premieres in") to "El video todavía no se ha estrenado.",
        listOf("HTTP Error 429", "Too Many Requests") to
            "El sitio está limitando las descargas. Intenta de nuevo en unos minutos.",
        listOf("HTTP Error 403", "Forbidden") to
            "El sitio rechazó la descarga. Prueba actualizar el motor en Opciones.",
        listOf("No space left on device") to "No hay espacio suficiente en tu teléfono.",
        listOf(
            "Unable to download webpage", "Failed to resolve", "Network is unreachable",
            "Temporary failure in name resolution", "Connection refused", "timed out"
        ) to "No hay conexión a internet o el sitio no responde.",
        listOf("Unable to extract", "yt-dlp -U") to
            "El sitio cambió y el motor necesita actualizarse. Ve a Opciones → Actualizar."
    )

    fun amigable(mensaje: String?): String {
        val m = mensaje ?: return "Ocurrió un error desconocido."
        reglas.forEach { (claves, texto) ->
            if (claves.any { m.contains(it, ignoreCase = true) }) return texto
        }
        // Sin traducción conocida: la línea de error original, recortada
        val linea = m.lines().lastOrNull { it.contains("ERROR") } ?: m.lines().firstOrNull() ?: m
        return linea.take(300)
    }
}
