package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchivosTest {
    @Test fun temporales() {
        assertTrue(Archivos.esTemporal(File("video.mp4.part")))
        assertTrue(Archivos.esTemporal(File("video.f137.mp4")))
        assertFalse(Archivos.esTemporal(File("video.mp4")))
    }

    @Test fun nombreSinIdNiExtension() =
        assertEquals("Mi canción", Archivos.nombreBonito(File("Mi canción [dQw4w9WgXcQ].mp3")))

    @Test fun tamanos() {
        assertEquals("1.0 MB", Archivos.tamano(1024L * 1024))
        assertEquals("2.00 GB", Archivos.tamano(2L * 1024 * 1024 * 1024))
        assertEquals("5 KB", Archivos.tamano(5 * 1024))
    }

    @Test fun tipos() {
        assertTrue(Archivos.esAudio(File("a.mp3")))
        assertTrue(Archivos.esMedia(File("a.mp4")))
        assertFalse(Archivos.esMedia(File("a.vtt")))
    }
}
