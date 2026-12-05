package com.felipe.descargador

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatosTest {
    @Test fun videoLimitaLaAltura() {
        val a = Formatos.video(720, subtitulos = false)
        assertTrue(a.any { it.contains("height<=720") })
        assertFalse(a.contains("--write-subs"))
    }

    @Test fun videoConSubtitulos() =
        assertTrue(Formatos.video(null, subtitulos = true).contains("--embed-subs"))

    @Test fun audioEsMp3ConPortada() {
        val a = Formatos.audio()
        assertTrue(a.contains("-x") && a.contains("mp3") && a.contains("--embed-thumbnail"))
        assertTrue(Formatos.esSoloAudio(a))
    }

    @Test fun claves() {
        assertTrue(Formatos.esSoloAudio(Formatos.deClave("audio", true)))
        assertTrue(Formatos.deClave("h480", false).any { it.contains("height<=480") })
        assertFalse(Formatos.esSoloAudio(Formatos.deClave("mejor", false)))
    }
}
