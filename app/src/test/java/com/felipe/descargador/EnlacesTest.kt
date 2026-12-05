package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnlacesTest {
    @Test fun variosEnlacesEnUnTexto() {
        val t = "Mira esto: https://youtu.be/abc123 y también\nhttps://www.tiktok.com/@x/video/99, ¡y otra vez https://youtu.be/abc123!"
        assertEquals(listOf("https://youtu.be/abc123", "https://www.tiktok.com/@x/video/99"), Enlaces.extraer(t))
    }

    @Test fun textoSinEnlaces() = assertTrue(Enlaces.extraer("hola").isEmpty())

    @Test fun enlaceCorto() {
        assertEquals("youtube.com/watch?v=abc", Enlaces.corto("https://www.youtube.com/watch?v=abc"))
        assertTrue(Enlaces.corto("https://example.com/" + "a".repeat(100)).endsWith("…"))
    }
}
