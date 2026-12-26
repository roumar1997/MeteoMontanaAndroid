package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.theme.Sans

private const val MIN_QUERY = 2

/** Elegir una escuela escribiendo su nombre: en los filtros y en los avisos de quedadas. */
@Composable
internal fun SchoolPickerSheet(
    results: List<School>, onQuery: (String) -> Unit, onPick: (School) -> Unit, onDismiss: () -> Unit,
    title: String = stringResource(R.string.meetups_screen_v2_buscar_escuela), note: String? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Al volver tras cerrarla el sistema se recupera el texto, pero no los resultados.
    LaunchedEffect(Unit) { if (query.isNotEmpty()) onQuery(query) }
    FloatingSheet(title, onDismiss, subtitle = note) {
        FloatingSearchField(
            query, { query = it; onQuery(it) }, stringResource(R.string.meetups_screen_v2_ej_zarzalejo_pedriza), Modifier.fillMaxWidth(), onPage = true
        )
        // Alto mínimo: la hoja no salta mientras llegan los resultados.
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = (LocalConfiguration.current.screenHeightDp / 2).dp)) {
            if (results.isEmpty() && query.length >= MIN_QUERY) SheetNote(stringResource(R.string.meetups_screen_v2_sin_resultados))
            results.distinctBy { it.id }.forEachIndexed { i, school ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(school) }.defaultMinSize(minHeight = 50.dp).padding(vertical = 8.dp)) {
                    Text(school.name, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    school.location?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp) }
                }
            }
        }
    }
}
