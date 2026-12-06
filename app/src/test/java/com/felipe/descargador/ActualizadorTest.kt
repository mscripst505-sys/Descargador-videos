package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActualizadorTest {

    @Test fun comparaVersiones() {
        assertTrue(Actualizador.esMasNueva("5.7", "5.6"))
        assertTrue(Actualizador.esMasNueva("v5.5", "5.4.6"))
        assertTrue(Actualizador.esMasNueva("5.10", "5.9"))
        assertTrue(Actualizador.esMasNueva("6.0", "5.9.9"))
        assertFalse(Actualizador.esMasNueva("5.6", "5.6"))
        assertFalse(Actualizador.esMasNueva("5.6", "5.6.0"))
        assertFalse(Actualizador.esMasNueva("5.4.6", "5.5"))
    }

    @Test fun eligeApkSegunCelular() {
        assertEquals("NeonFox-arm64.apk", Actualizador.nombreApk(arrayOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("NeonFox-armv7.apk", Actualizador.nombreApk(arrayOf("armeabi-v7a")))
        assertNull(Actualizador.nombreApk(arrayOf("x86_64")))
    }

    @Test fun limpiaNotas() {
        val md = "## NeonFox 5.7\n\n- **Actualiza sola:** ver [la página](https://x.com).\n\n**Instalar:** descarga el APK."
        val r = Actualizador.limpiarNotas(md)
        assertEquals("• Actualiza sola: ver la página.", r)
    }

    @Test fun notasSegunIdioma() {
        val md = "Hola\n<!-- en -->\nHello"
        assertEquals("Hello", Actualizador.notasEnIdioma(md, true).trim())
        assertEquals("Hola", Actualizador.notasEnIdioma(md, false).trim())
        assertEquals("Solo", Actualizador.notasEnIdioma("Solo", true))
    }

    @Test fun sinTablaDeVerificacion() {
        val md = "Hola\n<!-- en -->\nHello\n\n<!-- verificacion -->\n| a | b |"
        assertEquals("Hello", Actualizador.notasEnIdioma(md, true).trim())
    }
}
