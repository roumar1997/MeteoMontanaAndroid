package com.meteomontana.android.ui.screens.detail


/** Pestañas de la ficha de escuela, bajo la tarjeta HOY. El mapa va por defecto (como en iOS). */
enum class SchoolTab(val guideKey: String) {
    MAP("detail_map"), BLOCKS("detail_blocks"), WEATHER("detail_weather"), NOTES("detail_notes")
}

/** Qué pone la pestaña de las vías: solo bloques, solo vías, o las dos cosas. */
enum class BlocksTabKind { BOULDERS, ROUTES, BOTH }

/**
 * "BLOQUES" si solo hay bloques, "VÍAS" si solo hay vías y "BLOQUES/VÍAS" si hay de las dos (`school.style` =
 * "Vía,Bloque"). Sin estilo, "BLOQUES". Pura, para poder probarla: la pantalla solo elige el texto.
 */
fun blocksTabKind(style: String?): BlocksTabKind {
    val styles = style?.split(",")?.map { it.trim().uppercase() }?.toSet().orEmpty()
    val hasRoutes = "VÍA" in styles || "VIA" in styles
    val hasBoulders = "BLOQUE" in styles
    return when {
        hasRoutes && hasBoulders -> BlocksTabKind.BOTH
        hasRoutes -> BlocksTabKind.ROUTES
        else -> BlocksTabKind.BOULDERS
    }
}
