package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErroresTest {
    @Test fun videoPrivado() =
        assertEquals("Este video es privado.", Errores.amigable("ERROR: [youtube] abc: Private video. Sign in"))

    @Test fun demasiadasPeticiones() =
        assertTrue(Errores.amigable("ERROR: HTTP Error 429: Too Many Requests").startsWith("El sitio está limitando"))

    @Test fun sinInternet() =
        assertTrue(Errores.amigable("ERROR: Unable to download webpage: <urlopen error>").contains("conexión"))

    @Test fun errorDesconocidoMuestraLineaOriginal() =
        assertEquals("ERROR: algo raro", Errores.amigable("WARNING: x\nERROR: algo raro"))

    @Test fun mensajeNulo() =
        assertEquals("Ocurrió un error desconocido.", Errores.amigable(null))
}
