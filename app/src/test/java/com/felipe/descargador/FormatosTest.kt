package com.felipe.descargador

import org.junit.Assert.assertEquals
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

    @Test fun capitulosYPatrocinios() {
        assertTrue(Formatos.video(null, false).contains("--embed-chapters"))
        assertFalse(Formatos.video(null, false).contains("--sponsorblock-remove"))
        assertTrue(Formatos.video(null, false, sinPatrocinios = true).contains("--sponsorblock-remove"))
        assertTrue(Formatos.audio(sinPatrocinios = true).any { it.contains("music_offtopic") })
    }

    @Test fun recorteDeAudio() {
        assertEquals("1:15", Formatos.tiempo(75))
        assertEquals("1:02:05", Formatos.tiempo(3725))
        assertEquals(listOf("--download-sections", "*0:10-0:40"), Formatos.recorte(10, 40))
    }
}
