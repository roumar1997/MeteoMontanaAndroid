package com.meteomontana.android.ui.screens.saved

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.profile.PageNote
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.EmptyNotice
import com.meteomontana.android.ui.screens.profile.TwoLines
import com.meteomontana.android.ui.screens.profile.cardOf
import com.meteomontana.android.ui.screens.users.FailureSheet
import com.meteomontana.android.util.CatalogLabels
import com.meteomontana.db.SavedSchool

/** Escuelas guardadas: se abren sin cobertura y se quitan cuando ya no hacen falta. */
@Composable
fun SavedSchoolsScreen(onBack: () -> Unit, onOpen: (String) -> Unit, viewModel: SavedSchoolsViewModel = hiltViewModel()) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val failed by viewModel.failed.collectAsStateWithLifecycle()
    FloatingListPage(stringResource(R.string.profile_saved_schools), onBack) {
        val schools = saved
        when {
            schools == null -> item(key = "wait") { DiaryNotice(true, null) {} }
            schools.isEmpty() -> item(key = "none") { EmptyNotice(CumbreIcons.Download, stringResource(R.string.ac_none_saved), stringResource(R.string.ac_none_saved_note)) }
            else -> {
                item(key = "note") { PageNote(stringResource(R.string.ac_saved_note)) }
                cardOf("saved", schools, { it.id }) { SavedRow(it, { onOpen(it.id) }) { viewModel.remove(it.id) } }
            }
        }
    }
    FailureSheet(if (failed) stringResource(R.string.ac_remove_saved_failed) else null, viewModel::dismissFailure)
}

@Composable
private fun SavedRow(s: SavedSchool, onOpen: () -> Unit, onRemove: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 58.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    var asking by remember { mutableStateOf(false) }
    Icon(CumbreIcons.Mountain, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    TwoLines(s.name, listOfNotNull(s.region?.let(CatalogLabels::region), s.rockType?.let(CatalogLabels::rock)).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f))
    Box(Modifier.size(44.dp).clickable(role = Role.Button) { asking = true }, contentAlignment = Alignment.Center) {
        Icon(CumbreIcons.Trash, stringResource(R.string.ac_remove_saved, s.name), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (asking) ConfirmSheet(stringResource(R.string.ac_remove_saved_title, s.name), stringResource(R.string.ac_remove_saved_note), stringResource(R.string.ac_remove), onRemove) { asking = false }
}
