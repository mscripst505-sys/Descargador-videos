package com.felipe.descargador

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdiomaTest {

    @After fun volverAlEspanol() { Idioma.ingles = false }

    @Test fun eligeElTextoSegunIdioma() {
        Idioma.ingles = false
        assertEquals("Hola", tr("Hola", "Hello"))
        Idioma.ingles = true
        assertEquals("Hello", tr("Hola", "Hello"))
    }

    @Test fun erroresEnIngles() {
        Idioma.ingles = true
        assertEquals("This video is private.", Errores.amigable("ERROR: [youtube] abc: Private video. Sign in"))
    }

    @Test fun subtitulosEnElIdiomaDeLaApp() {
        Idioma.ingles = true
        assertTrue(Formatos.video(null, true).contains("en.*,en"))
        Idioma.ingles = false
        assertTrue(Formatos.video(null, true).contains("es.*,es"))
    }
}
