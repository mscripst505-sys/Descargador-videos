package com.felipe.descargador

object Paleta {
    data class Color(val nombre: String, val hex: String, val estilo: Int)

    val colores = listOf(
        Color("Morado", "#6D5CF6", R.style.Color_0),
        Color("Índigo", "#3F51B5", R.style.Color_1),
        Color("Azul", "#1E88E5", R.style.Color_2),
        Color("Celeste", "#039BE5", R.style.Color_3),
        Color("Cian", "#00ACC1", R.style.Color_4),
        Color("Turquesa", "#00897B", R.style.Color_5),
        Color("Menta", "#26A69A", R.style.Color_6),
        Color("Verde", "#43A047", R.style.Color_7),
        Color("Lima", "#7CB342", R.style.Color_8),
        Color("Oliva", "#827717", R.style.Color_9),
        Color("Amarillo", "#F9A825", R.style.Color_10),
        Color("Ámbar", "#FFB300", R.style.Color_11),
        Color("Naranja", "#FB8C00", R.style.Color_12),
        Color("Coral", "#FF7043", R.style.Color_13),
        Color("Rojo", "#E53935", R.style.Color_14),
        Color("Rosa", "#EC407A", R.style.Color_15),
        Color("Fucsia", "#D81B60", R.style.Color_16),
        Color("Lavanda", "#9575CD", R.style.Color_17),
        Color("Café", "#6D4C41", R.style.Color_18),
        Color("Grafito", "#546E7A", R.style.Color_19),
    )
}
