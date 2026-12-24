package com.meteomontana.android.ui.screens.detail


/** Pestañas de la ficha de escuela, bajo la tarjeta HOY. El mapa va por defecto (como en iOS). */
enum class SchoolTab(val guideKey: String) {
    MAP("detail_map"), BLOCKS("detail_blocks"), WEATHER("detail_weather"), NOTES("detail_notes")
}
