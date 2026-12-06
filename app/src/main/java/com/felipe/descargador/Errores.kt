package com.felipe.descargador

/** Convierte los errores técnicos del motor en mensajes claros en español */
object Errores {

    private val reglas: List<Pair<List<String>, String>> get() = listOf(
        listOf("Unsupported URL") to tr("Este sitio o enlace no es compatible.", "This site or link isn't supported."),
        listOf("Private video", "This video is private") to tr("Este video es privado.", "This video is private."),
        listOf("Sign in to confirm your age", "age-restricted", "age restricted") to
            tr("El video tiene restricción de edad y no se puede descargar.", "This video is age-restricted and can't be downloaded."),
        listOf("members-only", "Join this channel") to tr("El video es solo para miembros del canal.", "This video is for channel members only."),
        listOf("Video unavailable", "This video is unavailable", "has been removed", "404: Not Found") to
            tr("El video ya no está disponible.", "This video is no longer available."),
        listOf("live event will begin", "Premieres in") to tr("El video todavía no se ha estrenado.", "This video hasn't premiered yet."),
        listOf("HTTP Error 429", "Too Many Requests") to
            tr("El sitio está limitando las descargas. Intenta de nuevo en unos minutos.", "The site is limiting downloads. Try again in a few minutes."),
        listOf("HTTP Error 403", "Forbidden") to
            tr("El sitio rechazó la descarga. Prueba actualizar el motor en Opciones.", "The site rejected the download. Try updating the engine in Settings."),
        listOf("No space left on device") to tr("No hay espacio suficiente en tu teléfono.", "There's not enough space on your phone."),
        listOf(
            "Unable to download webpage", "Failed to resolve", "Network is unreachable",
            "Temporary failure in name resolution", "Connection refused", "timed out"
        ) to tr("No hay conexión a internet o el sitio no responde.", "No internet connection, or the site isn't responding."),
        listOf("Unable to extract", "yt-dlp -U") to
            tr("El sitio cambió y el motor necesita actualizarse. Ve a Opciones → Actualizar.", "The site changed and the engine needs an update. Go to Settings → Update.")
    )

    fun amigable(mensaje: String?): String {
        val m = mensaje ?: return tr("Ocurrió un error desconocido.", "An unknown error occurred.")
        reglas.forEach { (claves, texto) ->
            if (claves.any { m.contains(it, ignoreCase = true) }) return texto
        }
        // Sin traducción conocida: la línea de error original, recortada
        val linea = m.lines().lastOrNull { it.contains("ERROR") } ?: m.lines().firstOrNull() ?: m
        return linea.take(300)
    }
}
