package com.felipe.descargador

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class Estado { EN_ESPERA, DESCARGANDO, PAUSADO, LISTO, ERROR, CANCELADO }

data class Tarea(
    val id: String,
    val url: String,
    val titulo: String,
    val args: List<String>,
    val estado: Estado = Estado.EN_ESPERA,
    val progreso: Int = 0,
    val mensaje: String = ""
) {
    /** Todavía no termina: en espera, descargando o en pausa */
    val activa: Boolean get() = estado == Estado.EN_ESPERA || estado == Estado.DESCARGANDO || estado == Estado.PAUSADO
}

/** Lista de descargas compartida entre la pantalla y el servicio */
object Cola {
    private val _tareas = MutableStateFlow<List<Tarea>>(emptyList())
    val tareas: StateFlow<List<Tarea>> = _tareas

    private var contador = 0

    @Synchronized
    fun nuevoId(): String = "d${System.currentTimeMillis()}_${contador++}"

    fun agregar(t: Tarea) = _tareas.update { it + t }

    /** Agrega muchas de una sola vez (listas grandes) */
    fun agregarVarias(ts: List<Tarea>) = _tareas.update { it + ts }

    fun actualizar(id: String, cambio: (Tarea) -> Tarea) =
        _tareas.update { lista -> lista.map { if (it.id == id) cambio(it) else it } }

    fun buscar(id: String): Tarea? = _tareas.value.firstOrNull { it.id == id }

    fun siguiente(): Tarea? = _tareas.value.firstOrNull { it.estado == Estado.EN_ESPERA }

    /** Hay algo descargando o esperando turno (las pausadas no cuentan) */
    fun hayActivas(): Boolean = _tareas.value.any { it.estado == Estado.EN_ESPERA || it.estado == Estado.DESCARGANDO }

    /** Toma la siguiente en espera y la marca como descargando, sin que otra descarga la tome a la vez */
    @Synchronized
    fun tomarSiguiente(): Tarea? {
        var tomada: Tarea? = null
        _tareas.update { lista ->
            val i = lista.indexOfFirst { it.estado == Estado.EN_ESPERA }
            if (i < 0) lista
            else lista.toMutableList().also {
                tomada = it[i].copy(estado = Estado.DESCARGANDO, mensaje = tr("Iniciando…", "Starting…"))
                it[i] = tomada!!
            }
        }
        return tomada
    }

    /** Pone en pausa (si estaba descargando, el servicio detiene el proceso) */
    fun pausar(id: String) = actualizar(id) {
        if (it.estado == Estado.EN_ESPERA || it.estado == Estado.DESCARGANDO)
            it.copy(estado = Estado.PAUSADO, mensaje = "")
        else it
    }

    /** Sigue desde donde se quedó */
    fun reanudar(id: String) = actualizar(id) {
        if (it.estado == Estado.PAUSADO) it.copy(estado = Estado.EN_ESPERA, mensaje = "") else it
    }

    fun limpiarTerminadas() = _tareas.update { lista -> lista.filter { it.activa } }

    /** Vuelve a poner en la cola una descarga que falló o se canceló */
    fun reintentar(id: String) = actualizar(id) {
        if (it.estado == Estado.ERROR || it.estado == Estado.CANCELADO)
            it.copy(estado = Estado.EN_ESPERA, progreso = 0, mensaje = "")
        else it
    }

    /** Carga la cola guardada (solo si todavía no hay nada en memoria) */
    fun restaurar(tareas: List<Tarea>) = _tareas.update { actual -> if (actual.isEmpty()) tareas else actual }
}
