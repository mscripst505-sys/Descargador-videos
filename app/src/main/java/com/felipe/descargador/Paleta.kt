package com.felipe.descargador

object Paleta {
    data class Color(val nombre: String, val hex: String, val estilo: Int)

    val colores: List<Color> get() = listOf(
        Color(tr("Morado", "Purple"), "#6D5CF6", R.style.Color_0),
        Color(tr("Índigo", "Indigo"), "#3F51B5", R.style.Color_1),
        Color(tr("Azul", "Blue"), "#1E88E5", R.style.Color_2),
        Color(tr("Celeste", "Sky"), "#039BE5", R.style.Color_3),
        Color(tr("Cian", "Cyan"), "#00ACC1", R.style.Color_4),
        Color(tr("Turquesa", "Teal"), "#00897B", R.style.Color_5),
        Color(tr("Menta", "Mint"), "#26A69A", R.style.Color_6),
        Color(tr("Verde", "Green"), "#43A047", R.style.Color_7),
        Color(tr("Lima", "Lime"), "#7CB342", R.style.Color_8),
        Color(tr("Oliva", "Olive"), "#827717", R.style.Color_9),
        Color(tr("Amarillo", "Yellow"), "#F9A825", R.style.Color_10),
        Color(tr("Ámbar", "Amber"), "#FFB300", R.style.Color_11),
        Color(tr("Naranja", "Orange"), "#FB8C00", R.style.Color_12),
        Color(tr("Coral", "Coral"), "#FF7043", R.style.Color_13),
        Color(tr("Rojo", "Red"), "#E53935", R.style.Color_14),
        Color(tr("Rosa", "Pink"), "#EC407A", R.style.Color_15),
        Color(tr("Fucsia", "Fuchsia"), "#D81B60", R.style.Color_16),
        Color(tr("Lavanda", "Lavender"), "#9575CD", R.style.Color_17),
        Color(tr("Café", "Brown"), "#6D4C41", R.style.Color_18),
        Color(tr("Grafito", "Graphite"), "#546E7A", R.style.Color_19),
    )
}
