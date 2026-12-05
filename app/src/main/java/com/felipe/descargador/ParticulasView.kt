package com.felipe.descargador

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Capa transparente que dibuja una explosión de partículas */
class ParticulasView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private class Particula(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        val radio: Float, val color: Int, var vida: Float, val giro: Float, val cuadrada: Boolean
    )

    private val particulas = mutableListOf<Particula>()
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    private var ultimo = 0L
    private val densidad = resources.displayMetrics.density

    init {
        isClickable = false
        isFocusable = false
    }

    fun explotar(x: Float, y: Float, colores: List<Int>, cantidad: Int = 46) {
        repeat(cantidad) {
            val angulo = Random.nextDouble(0.0, Math.PI * 2)
            val rapidez = Random.nextDouble(260.0, 900.0).toFloat() * densidad / 2.6f
            particulas.add(
                Particula(
                    x = x, y = y,
                    vx = (cos(angulo) * rapidez).toFloat(),
                    vy = (sin(angulo) * rapidez).toFloat() - 180f * densidad / 2.6f,
                    radio = Random.nextDouble(2.5, 6.0).toFloat() * densidad,
                    color = colores[Random.nextInt(colores.size)],
                    vida = 1f,
                    giro = Random.nextDouble(0.7, 1.3).toFloat(),
                    cuadrada = Random.nextBoolean()
                )
            )
        }
        ultimo = 0L
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (particulas.isEmpty()) return
        val ahora = System.nanoTime()
        val dt = if (ultimo == 0L) 0.016f else ((ahora - ultimo) / 1e9f).coerceAtMost(0.05f)
        ultimo = ahora
        val gravedad = 1400f * densidad / 2.6f

        val it = particulas.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.vy += gravedad * dt
            p.vx *= 0.985f
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vida -= dt * 0.9f * p.giro
            if (p.vida <= 0f) { it.remove(); continue }
            pincel.color = p.color
            pincel.alpha = (255 * p.vida.coerceIn(0f, 1f)).toInt()
            val r = p.radio * (0.5f + p.vida / 2f)
            if (p.cuadrada) canvas.drawRect(p.x - r, p.y - r, p.x + r, p.y + r, pincel)
            else canvas.drawCircle(p.x, p.y, r, pincel)
        }
        if (particulas.isNotEmpty()) postInvalidateOnAnimation()
    }
}
