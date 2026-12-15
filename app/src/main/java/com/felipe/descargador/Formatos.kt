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

    /** Formatos de audio que se pueden elegir en Opciones */
    data class FormatoAudio(val clave: String, val nombre: String, val es: String, val en: String, val kbps: Int)

    val formatosAudio = listOf(
        FormatoAudio("mp3", "MP3", "MP3 · funciona en cualquier bocina, carro o tele", "MP3 · plays on any speaker, car or TV", 256),
        FormatoAudio("m4a", "M4A", "M4A · misma calidad, pesa menos (en YouTube no se convierte)", "M4A · same quality, smaller (not re-encoded on YouTube)", 160),
        FormatoAudio("opus", "Opus", "Opus · el más ligero, sin portada", "Opus · smallest, no cover art", 140),
        FormatoAudio("flac", "FLAC", "FLAC · para editar; pesa mucho y no mejora el sonido", "FLAC · for editing; very large and doesn't improve the sound", 900)
    )

    fun formatoAudio(clave: String?) = formatosAudio.firstOrNull { it.clave == clave } ?: formatosAudio[0]

    /** Audio con título y artista incrustados (y portada en MP3 y M4A) */
    fun audio(sinPatrocinios: Boolean = false, formato: String = "mp3"): List<String> {
        val f = formatoAudio(formato).clave
        // Pedir de entrada el audio que ya viene en ese formato evita convertirlo (y perder calidad)
        val origen = when (f) {
            "m4a" -> "ba[ext=m4a]/ba/b"
            "opus" -> "ba[acodec=opus]/ba/b"
            else -> "ba/b"
        }
        val a = mutableListOf("-f", origen, "-x", "--audio-format", f)
        when (f) {
            "mp3" -> a += listOf("--audio-quality", "0")
            "m4a" -> a += listOf("--audio-quality", "256K")
            "opus" -> a += listOf("--audio-quality", "160K")
        }
        // La portada solo se puede incrustar con FFmpeg en MP3 y M4A (Opus y FLAC necesitan otra librería)
        if (f == "mp3" || f == "m4a") a += listOf("--embed-thumbnail", "--convert-thumbnails", "jpg")
        a += listOf("--embed-metadata", "--no-playlist")
        // En música, también quita intros, partes habladas y segmentos sin música
        if (sinPatrocinios) a += listOf("--sponsorblock-remove", "sponsor,selfpromo,interaction,intro,outro,music_offtopic")
        return a
    }

    /** Argumentos a partir de la clave de calidad guardada ("mejor", "h720", "audio"…) */
    fun deClave(clave: String, subtitulos: Boolean, sinPatrocinios: Boolean = false, formatoAudio: String = "mp3"): List<String> = when {
        clave == "audio" -> audio(sinPatrocinios, formatoAudio)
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
