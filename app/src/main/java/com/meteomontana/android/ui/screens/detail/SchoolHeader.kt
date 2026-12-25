package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoButton
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoFinderViewModel
import com.meteomontana.android.ui.components.ProcessionaryIcon
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeaderButton
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingBar
import com.meteomontana.android.ui.guide.LocalGuideController
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.presence.rememberPresenceToggle
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Serif

/** La cabecera de una escuela: arriba su nombre entero, con el chat y «Estoy aquí»; debajo, todo lo que se puede hacer con ella, a la vista. */
@Composable
internal fun SchoolHeader(
    s: SchoolDetailUiState.Success, tab: SchoolTab, ui: SchoolDetailUi, models: SchoolDetailModels, finder: SchoolPhotoFinderViewModel, exits: SchoolDetailExits
) {
    val presence by models.presence.state.collectAsStateWithLifecycle()
    val toggleHere = rememberPresenceToggle(presence, models.presence)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = Floating.Side).fillMaxWidth().floatingBar(Floating.HeaderShape).padding(start = 3.dp, end = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackIcon(exits.onBack)
            Text(
                s.school.name, Modifier.weight(1f).padding(end = 6.dp, top = 4.dp, bottom = 4.dp), color = colors.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 23.sp, platformStyle = NoFontPadding)
            )
            if (s.approaches.isNotEmpty()) FloatingHeaderIcon(Icons.AutoMirrored.Outlined.DirectionsWalk, stringResource(R.string.fl_menu_approaches), { ui.sheet = DetailSheet.APPROACHES })
            FloatingHeaderIcon(CumbreIcons.Bubbles, stringResource(R.string.fl_menu_chat), { exits.onOpenSchoolChat(s.school.name) })
            FloatingHeaderIcon(
                CumbreIcons.Pin, stringResource(if (presence.here) R.string.fl_menu_leave else R.string.fl_menu_here), toggleHere,
                tint = if (presence.here) colors.primary else colors.onSurfaceVariant
            )
        }
        HorizontalDivider(Modifier.padding(horizontal = 10.dp), color = colors.outline)
        SchoolActions(s, tab, ui, models, finder)
    }
}

@Composable
private fun SchoolActions(s: SchoolDetailUiState.Success, tab: SchoolTab, ui: SchoolDetailUi, models: SchoolDetailModels, finder: SchoolPhotoFinderViewModel) {
    val context = LocalContext.current
    val guides = LocalGuideController.current
    val colors = MaterialTheme.colorScheme
    val alert = s.school.processionaryAlertActive
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val cell = Modifier.weight(1f)
        FloatingHeaderIcon(
            if (s.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder, stringResource(if (s.isFavorite) R.string.fl_unfavorite else R.string.fl_favorite),
            models.detail::toggleFavorite, cell, tint = if (s.isFavorite) colors.primary else colors.onSurfaceVariant
        )
        OfflineIcon(s, models.detail, cell) { ui.sheet = DetailSheet.OFFLINE }
        FloatingHeaderIcon(CumbreIcons.Directions, stringResource(R.string.fl_menu_directions), { openDirections(context, s.school.lat, s.school.lon) }, cell)
        val caterpillar = stringResource(if (alert) R.string.fl_menu_caterpillar_alert else R.string.fl_menu_caterpillar)
        FloatingHeaderButton({ ui.sheet = DetailSheet.PROCESSIONARY }, cell.semantics { contentDescription = caterpillar }) {
            ProcessionaryIcon(if (alert) colors.error else colors.onSurfaceVariant, Modifier.size(25.dp))
        }
        FloatingHeaderIcon(CumbreIcons.Search, stringResource(R.string.fl_search), { ui.sheet = DetailSheet.SEARCH }, cell)
        Box(cell, contentAlignment = Alignment.Center) { SchoolPhotoButton(s.school, finder, Modifier.guideTarget("detail.photo")) }
        FloatingHeaderIcon(CumbreIcons.Share, stringResource(R.string.fl_menu_share), { ui.sharing = true }, cell)
        FloatingHeaderIcon(CumbreIcons.Help, stringResource(com.meteomontana.android.core.ui.R.string.fl_help), {
            // La primera vez cuenta la pantalla y sigue con la pestaña; luego, solo la pestaña.
            if (!guides.startScreenAndTab("detail", tab.guideKey)) { guides.markUsed("detail"); ui.sheet = DetailSheet.HELP }
        }, cell.testTag("detail_help"))
    }
}

/** Flecha = sin guardar; aro = guardándose; ✓ relleno = guardada con sus fotos, y ✓ hueco si le faltan. */
@Composable
private fun OfflineIcon(s: SchoolDetailUiState.Success, viewModel: SchoolDetailViewModel, modifier: Modifier, onDetails: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val progress = s.descargaFotos
    val saving = stringResource(R.string.esc_saving)
    when {
        progress != null -> FloatingHeaderButton(onDetails, modifier.semantics { contentDescription = "$saving ${(progress * 100).toInt()} %" }) {
            CircularProgressIndicator({ progress.coerceIn(0.03f, 1f) }, Modifier.size(21.dp), color = primary, strokeWidth = 2.5.dp)
        }
        s.isSavingOffline -> FloatingHeaderButton({}, modifier.semantics { contentDescription = saving }) {
            CircularProgressIndicator(Modifier.size(21.dp), color = primary, strokeWidth = 2.5.dp)
        }
        s.isSavedOffline -> {
            val complete = missingPhotos(s, viewModel) == 0
            FloatingHeaderIcon(if (complete) Icons.Filled.CheckCircle else CumbreIcons.CheckCircle, stringResource(R.string.fl_menu_saved), onDetails, modifier, tint = primary)
        }
        else -> FloatingHeaderIcon(CumbreIcons.Download, stringResource(R.string.fl_menu_save), viewModel::toggleSaveOffline, modifier)
    }
}

/** Cuántas fotos de la escuela no están en el móvil; null mientras se mira. */
@Composable
private fun missingPhotos(s: SchoolDetailUiState.Success, viewModel: SchoolDetailViewModel): Int? {
    val missing by produceState<Int?>(null, s.blocks, s.isSavedOffline, s.descargaFotos == null) { value = viewModel.missingPhotos(s.blocks) }
    return missing
}

/** Qué hay guardado de la escuela, traer las fotos que falten o quitarla del móvil. */
@Composable
internal fun OfflineSheet(s: SchoolDetailUiState.Success, viewModel: SchoolDetailViewModel, onDismiss: () -> Unit) {
    val progress = s.descargaFotos
    val missing = missingPhotos(s, viewModel)
    FloatingSheet(stringResource(R.string.fl_menu_saved), onDismiss) {
        SheetNote(stringResource(R.string.esc_saved_note))
        if (progress != null) {
            SheetNote("${stringResource(R.string.fotos_offline_dialogs_v2_guardando_las_fotos)} · ${(progress * 100).toInt()} %", Modifier.padding(top = 8.dp))
            LinearProgressIndicator({ progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
            return@FloatingSheet
        }
        if (missing != null) SheetNote(
            if (missing == 0) stringResource(R.string.esc_photos_saved) else pluralStringResource(R.plurals.esc_photos_missing, missing, missing), Modifier.padding(top = 6.dp)
        )
        if (missing != null && missing > 0) SheetAction(CumbreIcons.Download, stringResource(R.string.esc_download_photos), { onDismiss(); viewModel.descargarFotosOffline() })
        SheetAction(CumbreIcons.Trash, stringResource(R.string.esc_remove_saved), { onDismiss(); viewModel.toggleSaveOffline() }, tint = MaterialTheme.colorScheme.error)
    }
}
