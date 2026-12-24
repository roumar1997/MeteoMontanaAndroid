package com.meteomontana.android.ui.screens.schools.explore

import com.meteomontana.android.ui.theme.Sans
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.GradePill

/** Lo que encuentra el buscador de Escuelas (a partir de dos letras): escuelas y, debajo, vías y bloques sueltos. */
@Composable
internal fun SpotlightCard(schools: List<School>, lines: List<LineSearchHit>, actions: SchoolsTabActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().padding(vertical = 6.dp)) {
        SpotlightTitle(stringResource(R.string.school_list_screen_v2_escuelas), schools.isEmpty())
        schools.forEach { s -> SpotlightRow(s.name, s.region.orEmpty(), { actions.openSchool(s.id) }) }
        HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outline)
        SpotlightTitle(stringResource(R.string.school_list_screen_vias_y_bloques), lines.isEmpty())
        lines.forEach { h ->
            val place = listOf(h.blockName.takeIf { h.lineName != null }?.let { stoneName(it) }, h.sectorName, h.schoolName)
            SpotlightRow(
                title = h.lineName ?: stoneName(h.blockName),
                detail = place.filterNot { it.isNullOrBlank() }.joinToString(" · "),
                onClick = { actions.openLine(h.schoolId, h.lineId, h.lineName ?: h.blockName) },
                hit = h
            )
        }
    }
}

@Composable
private fun SpotlightTitle(text: String, empty: Boolean) = Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
    Text(text, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (empty) Muted(stringResource(R.string.school_list_screen_v2_sin_resultados), Modifier.padding(top = 4.dp))
}

@Composable
private fun SpotlightRow(title: String, detail: String, onClick: () -> Unit, hit: LineSearchHit? = null) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    if (hit != null) LineThumb(hit.photoPath, hit.linePath, hit.grade)
    Column(Modifier.weight(1f)) {
        Text(title, style = rowTitle(15), color = MaterialTheme.colorScheme.onBackground, maxLines = 2)
        if (detail.isNotBlank()) Muted(detail, lines = 2)
    }
    if (hit != null) GradePill(hit.grade, lineId = hit.lineId)
    Icon(
        CumbreIcons.ChevronRight, contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
    )
}
