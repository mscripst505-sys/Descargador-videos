package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatosTest {
    private fun despues(a: List<String>, op: String) = a[a.indexOf(op) + 1]

    @Test
    fun mp3PorDefectoConPortada() {
        val a = Formatos.audio()
        assertEquals("mp3", despues(a, "--audio-format"))
        assertTrue(a.contains("--embed-thumbnail"))
        assertTrue(Formatos.esSoloAudio(a))
    }

    @Test
    fun m4aPideElAudioOriginalParaNoConvertir() {
        val a = Formatos.audio(false, "m4a")
        assertEquals("ba[ext=m4a]/ba/b", despues(a, "-f"))
        assertEquals("m4a", despues(a, "--audio-format"))
        assertTrue(a.contains("--embed-thumbnail"))
    }

    @Test
    fun opusYFlacSinPortada() {
        for (f in listOf("opus", "flac")) {
            val a = Formatos.audio(false, f)
            assertEquals(f, despues(a, "--audio-format"))
            assertFalse(a.contains("--embed-thumbnail"))
        }
    }

    @Test
    fun formatoDesconocidoUsaMp3() {
        assertEquals("mp3", despues(Formatos.deClave("audio", true, false, "xyz"), "--audio-format"))
        assertEquals("flac", despues(Formatos.deClave("audio", true, false, "flac"), "--audio-format"))
    }
}
