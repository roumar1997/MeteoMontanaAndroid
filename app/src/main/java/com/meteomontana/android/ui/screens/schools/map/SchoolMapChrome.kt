package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.RestrictionMarkButton
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingAction
import com.meteomontana.android.ui.components.floating.FloatingMapControls
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.MapControl
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.domain.util.PlaceOrder
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.CatalogLabels
import kotlin.math.roundToInt

// Lo que flota encima del mapa de una escuela: chips, sectores y parkings, y la columna de botones.

private val SectorGreen = Color(0xFF3F6B4A)
private val ParkingBlue = Color(0xFF1A56DB)

/** Qué enseñan los chips de arriba. */
internal class MapChipsState(
    val gradeLabel: String,
    val gradeActive: Boolean,
    val wind: Current?,
    val windOn: Boolean,
    val aspect: String?,
    val hasAspects: Boolean,
    val peopleHere: Int
)

internal class MapChipsActions(
    val onGrade: () -> Unit,
    val onWind: () -> Unit,
    val onAspect: () -> Unit,
    val onPeople: () -> Unit,
    val onPropose: () -> Unit
)

/** Grado · Viento · Orientación … y, siempre a la vista, «Proponer». */
@Composable
internal fun MapChipsRow(state: MapChipsState, actions: MapChipsActions, leading: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            // Aire por arriba y por abajo: el recorte del deslizamiento se comería la sombra.
            Modifier.weight(1f).clip(CircleShape).horizontalScroll(rememberScrollState()).padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            leading()
            if (state.peopleHere > 0) {
                FloatingPill(stringResource(R.string.fl_here_now, state.peopleHere), actions.onPeople, leading = CumbreIcons.People, minHeight = CHIP)
            }
            FloatingPill(state.gradeLabel, actions.onGrade, active = state.gradeActive, minHeight = CHIP)
            state.wind?.windDirection?.let { from ->
                FloatingPill(
                    stringResource(R.string.fl_kmh, state.wind.windSpeed.roundToInt()), actions.onWind, active = state.windOn, minHeight = CHIP,
                    // La flecha apunta hacia donde va el viento, como las estelas.
                    badge = { tint -> Icon(CumbreIcons.Location, stringResource(R.string.wind_map_toggle), Modifier.size(17.dp).rotate(from + 180f), tint = tint) }
                )
            }
            if (state.hasAspects) {
                FloatingPill(
                    state.aspect?.let { stringResource(R.string.esc_orientation_of, CatalogLabels.aspect(it)) } ?: stringResource(R.string.fl_orientation), actions.onAspect, Modifier.guideTarget("detail_map.orientation"),
                    active = state.aspect != null, minHeight = CHIP
                )
            }
        }
        FloatingAction(stringResource(R.string.fl_propose), CumbreIcons.Plus, actions.onPropose, Modifier.guideTarget("detail_map.propose"))
    }
}

private val CHIP = 38.dp

/** Parkings y sectores, cada uno en su fila para buscar el que se quiere (Álvaro, 2026-12-23): tocar uno solo lleva el mapa allí. */
@Composable
internal fun MapPlacesRows(blocks: List<Block>, user: UserLocation?, lit: String?, onPlace: (Block) -> Unit) {
    val restrictions = LocalSchoolRestrictions.current
    val sectors = PlaceOrder.byProximity(blocks.filter { it.type == "ZONE" }, user?.lat, user?.lon)
    val parkings = PlaceOrder.byProximity(blocks.filter { it.type == "PARKING" }, user?.lat, user?.lon)
    if (sectors.isEmpty() && parkings.isEmpty()) return
    val stones = blocks.groupingBy { it.sectorBlockId }.eachCount()
    val sectorWord = stringResource(R.string.school_map_view_sector_fallback)
    val parkingWord = stringResource(R.string.school_map_view_parking_fallback)
    Column(Modifier.guideTarget("detail_map.places")) {
        PlacesRow(sectors) { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                PlacePill(s.name.ifBlank { sectorWord } + (stones[s.id]?.let { " · $it" } ?: ""), s.id == lit, "S", SectorGreen, CircleShape) { onPlace(s) }
                restrictions?.let { RestrictionMarkButton(it.allInSector(s.id)) }
            }
        }
        PlacesRow(parkings) { p -> PlacePill(p.name.ifBlank { parkingWord }, p.id == lit, "P", ParkingBlue, RoundedCornerShape(5.dp)) { onPlace(p) } }
    }
}

@Composable
private fun PlacesRow(places: List<Block>, pill: @Composable (Block) -> Unit) {
    if (places.isEmpty()) return
    LazyRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = Floating.Side, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically
    ) { items(places, key = { it.id }) { pill(it) } }
}

/** Con el mapa acercado o movido, cómo volver a verlo entero. */
@Composable
internal fun WholeSchoolPill(away: Boolean, onClick: () -> Unit) {
    if (away) FloatingPill(stringResource(R.string.fl_whole_school), onClick, leading = Icons.Outlined.CenterFocusWeak, minHeight = CHIP)
}

@Composable
private fun PlacePill(label: String, lit: Boolean, letter: String, color: Color, shape: Shape, onClick: () -> Unit) =
    FloatingPill(label, onClick, active = lit, minHeight = 34.dp, badge = { PlaceBadge(letter, color, shape) })

@Composable
private fun PlaceBadge(letter: String, color: Color, shape: Shape) {
    Box(Modifier.size(20.dp).clip(shape).background(color), contentAlignment = Alignment.Center) {
        Text(letter, color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, platformStyle = NoFontPadding))
    }
}

/** Capas, la escuela entera y dónde estoy. */
@Composable
internal fun SchoolMapControls(onLayers: () -> Unit, onSchool: () -> Unit, onMe: (() -> Unit)?, modifier: Modifier = Modifier) {
    FloatingMapControls(
        listOfNotNull(
            MapControl(CumbreIcons.Layers, stringResource(R.string.fl_layers_title), onLayers),
            MapControl(Icons.Outlined.CenterFocusWeak, stringResource(R.string.fl_whole_school), onSchool),
            onMe?.let { MapControl(CumbreIcons.Location, stringResource(R.string.fl_my_location), it) }
        ),
        modifier
    )
}

/** Tras «Ver en el mapa»: de qué piedra se trata y cómo abrirla, sin taparla. */
@Composable
internal fun PointedStoneCard(stone: Block, onOpen: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Floating.Side).floatingCard().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stoneName(stone.name), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, platformStyle = NoFontPadding)
            )
            Text(
                AppText.lineCount(stone.lines.size, stone.discipline), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = TextStyle(fontFamily = Sans, fontSize = 13.sp, platformStyle = NoFontPadding)
            )
        }
        FloatingPill(stringResource(R.string.map_card_open_stone), onOpen, active = true)
        IconButton(onClick = onClose) {
            Icon(CumbreIcons.Close, stringResource(com.meteomontana.android.core.ui.R.string.common_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
