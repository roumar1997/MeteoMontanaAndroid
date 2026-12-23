package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.data.map.MapStyles

// Tarjeta de la escuela tocada en el mapa de Escuelas y sus botones y chips.

/* ─────────────────────────────────────────────────────────────────────────── */

/** Estilos MapLibre raster (fuente única en MapStyles). Mismo origen que la PWA. */
internal val OSM_RASTER_STYLE get() = MapStyles.osmPaper
internal val DARK_RASTER_STYLE get() = MapStyles.darkPaper
internal val SATELLITE_RASTER_STYLE get() =
    MapStyles.raster("esri", MapStyles.SATELLITE, "© Esri", MapStyles.PAPER_BG)
