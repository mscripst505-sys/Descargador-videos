package com.felipe.descargador

import org.json.JSONArray
import org.json.JSONObject

/** Un acceso directo que la persona agregó en Inicio */
data class Sitio(val nombre: String, val url: String)

/** Guarda y lee los sitios personalizados como texto JSON */
object Sitios {

    const val MAXIMO = 12

    fun aJson(lista: List<Sitio>): String =
        JSONArray().apply {
            lista.forEach { put(JSONObject().put("n", it.nombre).put("u", it.url)) }
        }.toString()

    fun deJson(texto: String?): List<Sitio> {
        if (texto.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(texto)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val n = o.optString("n").trim()
                val u = o.optString("u").trim()
                if (n.isEmpty() || u.isEmpty()) null else Sitio(n, u)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
