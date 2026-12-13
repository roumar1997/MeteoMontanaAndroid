package com.meteomontana.android.ui.screens.schools

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.CumbreSheetShape
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.ui.theme.terraFillColor

/**
 * Una sola fila bajo el selector Escuelas / Vías-Bloques: MAPA (sí o no), FILTROS (n), FAVS y el chip de días.
 * Sustituye a la barra "VER MAPA" y a la fila de filtros: la lista empieza mucho más arriba.
 */
@Composable
internal fun SchoolsToolbar(
    mapOn: Boolean,
    onToggleMap: () -> Unit,
    filtersOpen: Boolean,
    filterCount: Int,
    onOpenFilters: () -> Unit,
    onClearFilters: () -> Unit,
    /** null = sin estrella (pestaña Vías/Bloques). */
    favsOn: Boolean?,
    onToggleFavs: () -> Unit,
    /** null = sin chip de días (Quedadas los elige dentro de los filtros). */
    dayLabel: String?,
    daysOpen: Boolean = false,
    onToggleDays: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarPill(mapOn, onToggleMap, Modifier.weight(1f).guideTarget("schools.map")) { fg ->
            PillText(stringResource(R.string.schools_toolbar_map), fg)
        }
        // Con algún filtro puesto lleva su ✕ (quita los filtros sin abrir el panel) y necesita más sitio.
        ToolbarPill(filtersOpen || filterCount > 0, onOpenFilters, Modifier.weight(if (filterCount > 0) 1.9f else 1.4f)) { fg ->
            PillText(
                if (filterCount > 0) stringResource(R.string.schools_toolbar_filters_count, filterCount)
                else stringResource(R.string.common_filters), fg
            )
            if (filterCount > 0) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(fg.copy(alpha = 0.22f))
                        .clickable(onClickLabel = stringResource(R.string.schools_sheet_clear), onClick = onClearFilters),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Close, contentDescription = stringResource(R.string.schools_sheet_clear),
                        tint = fg, modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        if (favsOn != null) {
            val description = stringResource(R.string.favs_chip_desc)
            ToolbarPill(
                favsOn, onToggleFavs,
                Modifier.weight(1f).semantics { contentDescription = description; selected = favsOn }
            ) { fg ->
                Icon(if (favsOn) Icons.Filled.Star else Icons.Outlined.StarBorder, null, tint = fg, modifier = Modifier.size(12.dp))
                PillText(stringResource(R.string.favs_chip), fg)
            }
        }
        if (dayLabel != null) ToolbarPill(true, onToggleDays, Modifier.weight(1f)) { fg ->
            PillText(dayLabel, fg)
            Icon(if (daysOpen) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null, tint = fg, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ToolbarPill(on: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable RowScope.(Color) -> Unit) {
    val fill = terraFillColor()
    val fg = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(if (on) fill else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (on) fill else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) { content(fg) }
}

@Composable
private fun PillText(text: String, color: Color) {
    Text(text, style = EyebrowTextStyle, color = color, maxLines = 1, softWrap = false)
}

/**
 * Filtros en un panel inferior que NO bloquea lo de detrás: el mapa sigue a la vista, sus puntos cambian al filtrar y
 * MAPA / FILTROS se siguen pudiendo pulsar. (Una ModalBottomSheet se comía esos toques y se cerraba sola.)
 * Se cierra con el botón del resultado, con FILTROS, con «atrás» o arrastrando el asa hacia abajo.
 */
@Composable
internal fun FiltersSheet(
    resultCount: Int?,
    /** Texto del botón principal si no son escuelas. */
    resultLabel: String? = null,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val screen = LocalConfiguration.current.screenHeightDp
    // En móviles bajos se encoge más (el resto se desliza dentro) para que quede mapa a la vista.
    val maxBody = minOf(screen * 0.42f, screen - 440f).coerceAtLeast(180f).dp
    Column(
        modifier
            .fillMaxWidth()
            .shadow(12.dp, CumbreSheetShape)
            .background(MaterialTheme.colorScheme.background, CumbreSheetShape)
            // Los toques en los huecos del panel no llegan a la lista de debajo.
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding()
    ) {
        Box(
            Modifier.fillMaxWidth().height(40.dp).pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged > 40.dp.toPx()) onDismiss() }
                ) { _, delta -> dragged += delta }
            },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(32.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(40.dp)) {
                Icon(
                    Icons.Outlined.Close, contentDescription = stringResource(R.string.schools_sheet_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(Modifier.heightIn(max = maxBody).verticalScroll(rememberScrollState())) { content() }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetButton(
                resultLabel ?: if (resultCount != null) stringResource(R.string.schools_sheet_see_schools, resultCount)
                else stringResource(R.string.schools_sheet_see_results),
                filled = true, onClick = onDismiss, modifier = Modifier.weight(1f)
            )
            SheetButton(stringResource(R.string.schools_sheet_clear), filled = false, onClick = onClear, modifier = Modifier)
        }
    }
}

@Composable
private fun SheetButton(label: String, filled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val fill = terraFillColor()
    Row(
        modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(CircleShape)
            .background(if (filled) fill else Color.Transparent)
            .border(1.dp, if (filled) fill else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) { PillText(label, if (filled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant) }
}
