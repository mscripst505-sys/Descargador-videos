package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconosTest {

    @Test fun dominioLimpio() {
        assertEquals("pinterest.com", Iconos.dominio("https://www.pinterest.com/ideas?x=1"))
        assertEquals("facebook.com", Iconos.dominio("https://m.facebook.com"))
        assertEquals("vimeo.com", Iconos.dominio("http://vimeo.com:8080/a"))
    }

    @Test fun encuentraIconosEnLaPagina() {
        val html = """
            <head>
            <link rel="stylesheet" href="/estilo.css">
            <link rel="icon" href="/favicon-32.png" sizes="32x32">
            <link href="https://cdn.sitio.com/touch.png" rel="apple-touch-icon">
            <link rel="icon" href="/logo.svg">
            </head>
        """.trimIndent()
        val r = Iconos.buscarEnHtml(html, "https://sitio.com/")
        assertEquals(listOf("https://cdn.sitio.com/touch.png", "https://sitio.com/favicon-32.png"), r)
    }

    @Test fun paginaSinIconos() {
        assertTrue(Iconos.buscarEnHtml("<html><body>hola</body></html>", "https://a.com/").isEmpty())
    }
}
