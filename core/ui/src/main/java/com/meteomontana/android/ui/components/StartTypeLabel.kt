package com.meteomontana.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.core.ui.R

/**
 * Mapeo ÚNICO tipo de inicio → etiqueta traducida (SIT/STAND/JUMP/TRAV).
 * Lo usan el editor de topos (chips INICIO), las tarjetas del feed y la
 * imagen de compartir — no duplicar este mapeo en otro sitio.
 */
val START_TYPE_LABELS = listOf(
    "SIT" to R.string.topo_editor_start_sit,
    "SEMI" to R.string.topo_editor_start_semi,
    "STAND" to R.string.topo_editor_start_stand,
    "JUMP" to R.string.topo_editor_start_jump,
    "TRAV" to R.string.topo_editor_start_trav
)

/** Recurso de la etiqueta del tipo de inicio, o null si no se reconoce. */
fun startTypeLabelRes(startType: String?): Int? {
    // Al proponer viajan las siglas que se dibujan en la foto; el servidor las guarda con su nombre inglés.
    val code = when (startType?.uppercase()) { "PIE" -> "STAND"; "LANCE" -> "JUMP"; else -> startType?.uppercase() }
    return START_TYPE_LABELS.firstOrNull { it.first == code }?.second
}

/** Etiqueta traducida del tipo de inicio ("Sentado", "Pie"…), o null. */
@Composable
fun startTypeLabel(startType: String?): String? =
    startTypeLabelRes(startType)?.let { stringResource(it) }
