package com.felipe.descargador

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.ImageButton

/** Rebote y vibración ligera al tocar, como un teclado */
object Efectos {

    /** Se puede apagar desde Opciones → Efectos */
    @Volatile var activo = true

    @SuppressLint("ClickableViewAccessibility")
    fun rebote(v: View) {
        v.setOnTouchListener { vista, evento ->
            if (!activo) return@setOnTouchListener false
            when (evento.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    vista.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80)
                        .setInterpolator(null).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vista.animate().scaleX(1f).scaleY(1f).setDuration(320)
                        .setInterpolator(OvershootInterpolator(4f)).start()
                }
            }
            false // deja que el clic normal siga funcionando
        }
    }

    /** Aplica el rebote a todos los botones dentro de una vista */
    fun aplicarATodo(raiz: View) {
        if (raiz is Button || raiz is ImageButton) rebote(raiz)
        if (raiz is ViewGroup) for (i in 0 until raiz.childCount) aplicarATodo(raiz.getChildAt(i))
    }
}
