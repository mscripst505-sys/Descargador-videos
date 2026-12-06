package com.felipe.descargador

/** Argumentos de yt-dlp para cada tipo de descarga */
object Formatos {

    /** Video MP4 con la altura máxima indicada (null = la mejor disponible) */
    fun video(altura: Int?, subtitulos: Boolean, sinPatrocinios: Boolean = false): List<String> {
        val f = if (altura == null) "bv*+ba/b"
        else "bv*[height<=$altura]+ba/b[height<=$altura]/b"
        val a = mutableListOf("-f", f, "--merge-output-format", "mp4", "--no-playlist", "--embed-chapters")
        // Subtítulos en español (solo los que subió el autor), incrustados en el MP4
        if (subtitulos) a += listOf("--write-subs", "--sub-langs", if (Idioma.ingles) "en.*,en" else "es.*,es", "--embed-subs")
        // SponsorBlock: quita segmentos patrocinados (solo YouTube)
        if (sinPatrocinios) a += listOf("--sponsorblock-remove", "sponsor,selfpromo,interaction")
        return a
    }

    /** MP3 con portada, título y artista incrustados */
    fun audio(sinPatrocinios: Boolean = false): List<String> {
        val a = mutableListOf(
            "-f", "ba/b", "-x", "--audio-format", "mp3", "--audio-quality", "0",
            "--embed-thumbnail", "--convert-thumbnails", "jpg",
            "--embed-metadata", "--no-playlist"
        )
        // En música, también quita intros, partes habladas y segmentos sin música
        if (sinPatrocinios) a += listOf("--sponsorblock-remove", "sponsor,selfpromo,interaction,intro,outro,music_offtopic")
        return a
    }

    /** Argumentos a partir de la clave de calidad guardada ("mejor", "h720", "audio"…) */
    fun deClave(clave: String, subtitulos: Boolean, sinPatrocinios: Boolean = false): List<String> = when {
        clave == "audio" -> audio(sinPatrocinios)
        clave.startsWith("h") -> video(clave.drop(1).toIntOrNull(), subtitulos, sinPatrocinios)
        else -> video(null, subtitulos, sinPatrocinios)
    }

    /** "75" -> "1:15", "3725" -> "1:02:05" */
    fun tiempo(seg: Int): String {
        val h = seg / 3600; val m = (seg % 3600) / 60; val s = seg % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(java.util.Locale.US, "%d:%02d", m, s)
    }

    /** Descarga solo un tramo (por ejemplo, para un tono de llamada) */
    fun recorte(inicio: Int, fin: Int): List<String> =
        listOf("--download-sections", "*${tiempo(inicio)}-${tiempo(fin)}")

    fun esSoloAudio(args: List<String>) = args.contains("-x")
}
