package com.felipe.descargador

import org.junit.Assert.assertEquals
import org.junit.Test

class ColaTest {
    private fun nueva(estado: Estado): String {
        val id = Cola.nuevoId()
        Cola.agregar(Tarea(id = id, url = "https://x", titulo = "t", args = emptyList(), estado = estado))
        return id
    }

    @Test fun reintentarUnaFallida() {
        val id = nueva(Estado.ERROR)
        Cola.reintentar(id)
        assertEquals(Estado.EN_ESPERA, Cola.buscar(id)?.estado)
    }

    @Test fun reintentarNoTocaLasTerminadas() {
        val id = nueva(Estado.LISTO)
        Cola.reintentar(id)
        assertEquals(Estado.LISTO, Cola.buscar(id)?.estado)
    }

    @Test fun guardarYRecuperarLaCola() {
        val tareas = listOf(
            Tarea("a", "https://a", "Uno", listOf("-x"), Estado.DESCARGANDO, 40),
            Tarea("b", "https://b", "Dos", emptyList(), Estado.LISTO, 100, "Descargado")
        )
        val recuperadas = ColaGuardado.deJson(ColaGuardado.aJson(tareas))
        assertEquals(2, recuperadas.size)
        // Lo que se descargaba al cerrarse la app vuelve a la espera
        assertEquals(Estado.EN_ESPERA, recuperadas[0].estado)
        assertEquals(listOf("-x"), recuperadas[0].args)
        assertEquals(Estado.LISTO, recuperadas[1].estado)
    }

    @Test fun agregarMuchasDeGolpe() {
        val antes = Cola.tareas.value.size
        Cola.agregarVarias((1..300).map { Tarea(Cola.nuevoId(), "https://x/$it", "v$it", emptyList()) })
        assertEquals(antes + 300, Cola.tareas.value.size)
    }
}
