package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.components.CumbreSearchField
import com.meteomontana.android.ui.components.rememberKeyboardDismisser

import androidx.compose.material3.HorizontalDivider

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import com.meteomontana.android.domain.util.SchoolSearchKind
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.ui.theme.Terra

/**
 * Buscador de la escuela: vías, bloques, piedras, sectores y parkings.
 *
 * Unica responsabilidad: presentacion (Compose puro). Nada de aqui toca
 * MapLibre directamente — reciben datos y callbacks.
 */

/** Buscador de vías/bloques de la escuela (visible solo con el mapa abierto). */
@Composable
internal fun SchoolViaSearchBar(
    blocks: List<Block>,
    viewModel: SchoolDetailViewModel,
    /** Se llama al elegir un resultado (para cerrar el buscador que lo contiene). */
    onPicked: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    val closeKeyboard = rememberKeyboardDismisser()
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        CumbreSearchField(query, { query = it }, stringResource(R.string.map_mini_cards_buscar_vias_bloques),
            onSearch = { closeKeyboard() }, autoFocus = true)
        val q = query.trim()
        if (q.length >= 2) {
            val hits = remember(blocks, q) { com.meteomontana.android.domain.util.searchSchool(blocks, q) }
            if (hits.isEmpty()) {
                Text(stringResource(R.string.map_mini_cards_v2_sin_resultados_en_esta_escuela),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(2.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                ) {
                    hits.forEach { h ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable {
                                    closeKeyboard()
                                    when (h.kind) {
                                        // Sector/parking: la pestaña MAPA se centra en él y enseña su mini-ficha.
                                        SchoolSearchKind.SECTOR, SchoolSearchKind.PARKING -> viewModel.focusBlock(h.blockId)
                                        else -> viewModel.openVia(h.lineId, h.name)
                                    }
                                    query = ""
                                    onPicked()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SearchKindBadge(h.kind)
                            Spacer(Modifier.width(10.dp))
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text(h.label, style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false))
                            // Chip del grado con el color de grado de la app (como iOS).
                            h.grade?.let { g ->
                                Spacer(Modifier.width(8.dp))
                                Text(g.lowercase(), color = Color.White, maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier
                                        .background(com.meteomontana.android.ui.theme.gradeChipColor(g), CircleShape)
                                        .padding(horizontal = 9.dp, vertical = 2.dp))
                            }
                            }
                            // Derecha: «Sector»/«Parking» en gris, o el nombre de su piedra (como iOS).
                            val right = when (h.kind) {
                                SchoolSearchKind.SECTOR -> stringResource(R.string.school_search_kind_sector)
                                SchoolSearchKind.PARKING -> stringResource(R.string.school_search_kind_parking)
                                else -> h.parentName ?: if (h.lineCount > 0) h.lineCount.toString() else null
                            }
                            if (right != null) {
                                Spacer(Modifier.width(8.dp))
                                Text(right, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        if (h !== hits.last()) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

/** Etiqueta de tipo del resultado: icono de vía/bloque, o la misma S verde / P azul de los chips del mapa. */
@Composable
private fun SearchKindBadge(kind: SchoolSearchKind) {
    // Sin palabra debajo: el tipo se reconoce por el icono (y «Sector»/«Parking» van a la derecha).
    Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            when (kind) {
                SchoolSearchKind.SECTOR -> ZoneShapeIcon()
                SchoolSearchKind.PARKING -> ParkingShapeIcon()
                else -> androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(
                        if (kind == SchoolSearchKind.ROUTE) com.meteomontana.android.core.map.R.drawable.kind_route else com.meteomontana.android.core.map.R.drawable.kind_boulder),
                    contentDescription = null,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(com.meteomontana.android.ui.theme.Terra),
                    modifier = Modifier.height(18.dp)
                )
            }
        }
    }
}

/** P cuadrada azul — la forma real del marcador de parking. */
@Composable
internal fun ParkingShapeIcon() {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(R.drawable.ic_map_parking), null, Modifier.size(26.dp))
}

/** Polígono irregular terra — la forma real del marcador de piedra. */
@Composable
internal fun StoneShapeIcon() {
    MapButtonIcon(R.drawable.ic_btn_rocks, null, size = 22.dp)
}

/** Círculo verde con S — la forma real del marcador de zona/sector. */
@Composable
internal fun ZoneShapeIcon() {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(R.drawable.ic_map_sector), null, Modifier.size(26.dp))
}
