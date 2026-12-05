package com.felipe.descargador

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors

/** Guarda y aplica el color y el modo claro/oscuro elegidos */
object Tema {
    private fun prefs(c: Context) = c.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun indiceColor(c: Context) = prefs(c).getInt("color", 0).coerceIn(0, Paleta.colores.size - 1)
    fun usaFondo(c: Context) = prefs(c).getBoolean("colorFondo", false) && fondoDisponible()
    fun modo(c: Context) = prefs(c).getString("modo", "sistema") ?: "sistema"

    fun fondoDisponible() = Build.VERSION.SDK_INT >= 31 && DynamicColors.isDynamicColorAvailable()

    fun guardarColor(c: Context, i: Int) =
        prefs(c).edit().putInt("color", i).putBoolean("colorFondo", false).apply()

    fun guardarFondo(c: Context, si: Boolean) = prefs(c).edit().putBoolean("colorFondo", si).apply()

    fun guardarModo(c: Context, modo: String) {
        prefs(c).edit().putString("modo", modo).apply()
        aplicarModo(c)
    }

    fun aplicarModo(c: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (modo(c)) {
                "claro" -> AppCompatDelegate.MODE_NIGHT_NO
                "oscuro" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    /** Llamar antes de setContentView */
    fun aplicarColor(a: Activity) {
        if (usaFondo(a)) DynamicColors.applyToActivityIfAvailable(a)
        else a.theme.applyStyle(Paleta.colores[indiceColor(a)].estilo, true)
    }
}
