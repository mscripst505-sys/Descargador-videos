package com.felipe.descargador

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class Estado { EN_ESPERA, DESCARGANDO, LISTO, ERROR, CANCELADO }

data class Tarea(
    val id: String,
    val url: String,
    val titulo: String,
    val args: List<String>,
    val estado: Estado = Estado.EN_ESPERA,
    val progreso: Int = 0,
    val mensaje: String = ""
) {
    val activa: Boolean get() = estado == Estado.EN_ESPERA || estado == Estado.DESCARGANDO
}

/** Lista de descargas compartida entre la pantalla y el servicio */
object Cola {
    private val _tareas = MutableStateFlow<List<Tarea>>(emptyList())
    val tareas: StateFlow<List<Tarea>> = _tareas

    private var contador = 0

    @Synchronized
    fun nuevoId(): String = "d${System.currentTimeMillis()}_${contador++}"

    fun agregar(t: Tarea) = _tareas.update { it + t }

    fun actualizar(id: String, cambio: (Tarea) -> Tarea) =
        _tareas.update { lista -> lista.map { if (it.id == id) cambio(it) else it } }

    fun buscar(id: String): Tarea? = _tareas.value.firstOrNull { it.id == id }

    fun siguiente(): Tarea? = _tareas.value.firstOrNull { it.estado == Estado.EN_ESPERA }

    fun hayActivas(): Boolean = _tareas.value.any { it.activa }

    fun limpiarTerminadas() = _tareas.update { lista -> lista.filter { it.activa } }
}
