package com.felipe.descargador

/** Argumentos de yt-dlp para cada tipo de descarga */
object Formatos {

    /** Video MP4 con la altura máxima indicada (null = la mejor disponible) */
    fun video(altura: Int?, subtitulos: Boolean): List<String> {
        val f = if (altura == null) "bv*+ba/b"
        else "bv*[height<=$altura]+ba/b[height<=$altura]/b"
        val base = listOf("-f", f, "--merge-output-format", "mp4", "--no-playlist")
        // Subtítulos en español (solo los que subió el autor), incrustados en el MP4
        return if (subtitulos) base + listOf("--write-subs", "--sub-langs", "es.*,es", "--embed-subs")
        else base
    }

    /** MP3 con portada, título y artista incrustados */
    fun audio(): List<String> = listOf(
        "-f", "ba/b", "-x", "--audio-format", "mp3", "--audio-quality", "0",
        "--embed-thumbnail", "--convert-thumbnails", "jpg",
        "--embed-metadata", "--no-playlist"
    )

    /** Argumentos a partir de la clave de calidad guardada ("mejor", "h720", "audio"…) */
    fun deClave(clave: String, subtitulos: Boolean): List<String> = when {
        clave == "audio" -> audio()
        clave.startsWith("h") -> video(clave.drop(1).toIntOrNull(), subtitulos)
        else -> video(null, subtitulos)
    }

    fun esSoloAudio(args: List<String>) = args.contains("-x")
}
