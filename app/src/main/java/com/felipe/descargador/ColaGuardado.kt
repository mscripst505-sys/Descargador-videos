package com.felipe.descargador

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Guarda la cola en el teléfono para que sobreviva si Android cierra NeonFox */
object ColaGuardado {

    private fun archivo(ctx: Context) = File(ctx.filesDir, "cola.json")

    fun aJson(tareas: List<Tarea>): String {
        // Se guardan todas las activas y las 50 terminadas más recientes
        val activas = tareas.filter { it.activa }
        val terminadas = tareas.filter { !it.activa }.takeLast(50)
        val lista = tareas.filter { it in activas || it in terminadas }
        val arr = JSONArray()
        lista.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("url", t.url)
                put("titulo", t.titulo)
                put("args", JSONArray(t.args))
                put("estado", t.estado.name)
                put("progreso", t.progreso)
                put("mensaje", t.mensaje)
            })
        }
        return arr.toString()
    }

    fun deJson(texto: String): List<Tarea> {
        val arr = JSONArray(texto)
        return (0 until arr.length()).mapNotNull { i ->
            try {
                val o = arr.getJSONObject(i)
                val a = o.getJSONArray("args")
                val estado = Estado.valueOf(o.getString("estado"))
                val t = Tarea(
                    id = o.getString("id"),
                    url = o.getString("url"),
                    titulo = o.optString("titulo", "Video"),
                    args = (0 until a.length()).map { a.getString(it) },
                    estado = estado,
                    progreso = o.optInt("progreso", 0),
                    mensaje = o.optString("mensaje", "")
                )
                // Lo que se estaba descargando cuando se cerró la app vuelve a la espera
                if (estado == Estado.DESCARGANDO) t.copy(estado = Estado.EN_ESPERA, mensaje = tr("Se reanudará", "Will resume"))
                else t
            } catch (e: Exception) { null }
        }
    }

    fun guardar(ctx: Context, tareas: List<Tarea>) {
        try {
            val f = archivo(ctx)
            val tmp = File(f.parentFile, "cola.json.tmp")
            tmp.writeText(aJson(tareas))
            tmp.renameTo(f)
        } catch (e: Exception) { }
    }

    fun restaurar(ctx: Context) {
        try {
            val f = archivo(ctx)
            if (f.exists()) Cola.restaurar(deJson(f.readText()))
        } catch (e: Exception) { }
    }
}
