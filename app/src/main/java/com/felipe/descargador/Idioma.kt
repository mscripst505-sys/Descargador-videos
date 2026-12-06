package com.felipe.descargador

import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Idioma de la app: español o inglés.
 * Los textos de pantallas están en res/values (inglés) y res/values-es (español).
 * Los textos que se arman en el código usan tr("español", "english").
 */
object Idioma {

    /** true = inglés. Se calcula al abrir la app y al cambiar el idioma */
    @Volatile var ingles = false

    private fun guardado(c: Context): String =
        c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getString("idioma", "auto") ?: "auto"

    /**
     * "auto", "es" o "en".
     * En Android 13+ el idioma de cada app lo guarda el sistema (también se puede cambiar desde Ajustes);
     * en versiones anteriores lo guarda NeonFox.
     */
    fun elegido(c: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val l = AppCompatDelegate.getApplicationLocales()
            return if (l.isEmpty) "auto" else (l[0]?.language ?: "auto")
        }
        return guardado(c)
    }

    /** Aplica el idioma guardado a toda la app (llamar al iniciar) */
    fun aplicar(c: Context) {
        if (Build.VERSION.SDK_INT < 33) {
            val e = guardado(c)
            val lista = if (e == "auto") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(e)
            if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != lista.toLanguageTags()) {
                AppCompatDelegate.setApplicationLocales(lista)
            }
        }
        actualizar(c)
    }

    fun cambiar(c: Context, nuevo: String) {
        c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putString("idioma", nuevo).apply()
        val lista = if (nuevo == "auto") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(nuevo)
        AppCompatDelegate.setApplicationLocales(lista) // recarga las pantallas abiertas en el idioma nuevo
        actualizar(c)
    }

    /** Español si el idioma elegido (o el del teléfono) es español; inglés en cualquier otro caso */
    fun actualizar(c: Context) {
        val e = elegido(c)
        val idioma = if (e != "auto") e else Locale.getDefault().language
        ingles = idioma != "es"
    }
}

/** Texto en el idioma de la app */
fun tr(es: String, en: String): String = if (Idioma.ingles) en else es
