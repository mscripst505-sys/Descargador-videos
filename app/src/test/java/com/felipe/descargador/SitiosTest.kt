package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SitiosTest {

    @Test fun idaYVuelta() {
        val lista = listOf(Sitio("Pinterest", "https://pinterest.com"), Sitio("Vimeo", "https://vimeo.com"))
        assertEquals(lista, Sitios.deJson(Sitios.aJson(lista)))
    }

    @Test fun textoDanadoNoRompe() {
        assertTrue(Sitios.deJson("esto no es json").isEmpty())
        assertTrue(Sitios.deJson(null).isEmpty())
    }

    @Test fun normalizaDirecciones() {
        assertEquals("https://pinterest.com", Enlaces.normalizarSitio("pinterest.com"))
        assertEquals("https://www.vimeo.com/canal", Enlaces.normalizarSitio(" https://www.vimeo.com/canal "))
        assertEquals("http://ejemplo.mx", Enlaces.normalizarSitio("http://ejemplo.mx"))
        assertNull(Enlaces.normalizarSitio("hola"))
        assertNull(Enlaces.normalizarSitio(""))
        assertNull(Enlaces.normalizarSitio(null))
    }
}
