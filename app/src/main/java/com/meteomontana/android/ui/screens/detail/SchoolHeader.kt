package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import com.meteomontana.android.ui.components.floating.stopsTaps
import com.meteomontana.android.ui.guide.LocalGuideController
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import kotlinx.coroutines.delay

/**
 * La cabecera de una escuela, en una sola fila para dejar sitio al mapa (Álvaro, 2026-12-27): su nombre y lo imprescindible. El resto, en
 * [SchoolMoreButton].
 */
@Composable
internal fun SchoolHeader(s: SchoolDetailUiState.Success, ui: SchoolDetailUi, models: SchoolDetailModels, finder: SchoolPhotoFinderViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    // Con el nombre entero los iconos se apartan un momento.
    var whole by remember { mutableStateOf(false) }
    LaunchedEffect(whole) { if (whole) { delay(WHOLE_NAME_MS); whole = false } }
    Row(
        Modifier.padding(horizontal = Floating.Side).fillMaxWidth().floatingBar(Floating.HeaderShape).stopsTaps().padding(start = 3.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackIcon(onBack)
        SchoolName(s.school.name.trim(), whole) { whole = !whole }
        if (whole) return@Row
        val cell = Modifier.width(34.dp)
        if (s.school.processionaryAlertActive) CaterpillarAlert(cell) { ui.sheet = DetailSheet.PROCESSIONARY }
        SchoolPhotoButton(s.school, finder, cell.guideTarget("detail.photo"))
        FloatingHeaderIcon(CumbreIcons.Directions, stringResource(R.string.fl_menu_directions), { openDirections(context, s.school.lat, s.school.lon) }, cell)
        OfflineIcon(s, models.detail, cell) { ui.sheet = DetailSheet.OFFLINE }
        FloatingHeaderIcon(
            if (s.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder, stringResource(if (s.isFavorite) R.string.fl_unfavorite else R.string.fl_favorite),
            models.detail::toggleFavorite, cell, tint = if (s.isFavorite) colors.primary else colors.onSurfaceVariant
        )
        FloatingHeaderIcon(CumbreIcons.Share, stringResource(R.string.fl_menu_share), { ui.sharing = true }, cell)
        SchoolMoreButton(ui, models, cell)
    }
}

private const val WHOLE_NAME_MS = 5000L

/** El nombre se encoge, baja a dos líneas y, si aun así no cabe, se corta; al tocarlo sale entero. */
@Composable
private fun RowScope.SchoolName(name: String, whole: Boolean, onClick: () -> Unit) = Box(
    Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(end = 4.dp), contentAlignment = Alignment.CenterStart
) {
    BasicText(
        // Una sola palabra no se parte en dos líneas.
        name, Modifier.heightIn(max = 48.dp), maxLines = if (' ' in name) 2 else 1, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, lineHeight = 1.12.em, platformStyle = NoFontPadding),
        autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = if (whole) 22.sp else 19.sp, stepSize = 0.5.sp)
    )
}

/** La oruga con su «!»: hay aviso de procesionaria. Al tocarla, qué es y qué hacer. */
@Composable
private fun CaterpillarAlert(modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.fl_menu_caterpillar_alert)
    val red = MaterialTheme.colorScheme.error
    FloatingHeaderButton(onClick, modifier.semantics { contentDescription = label }.testTag("detail_caterpillar")) {
        ProcessionaryIcon(red, Modifier.size(23.dp))
        Box(Modifier.align(Alignment.Center).offset(x = 10.dp, y = (-10).dp).size(15.dp).clip(CircleShape).background(red), contentAlignment = Alignment.Center) {
            Text("!", color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, platformStyle = NoFontPadding))
        }
    }
}

/** El resto de acciones. En color mientras se esté marcado como que se está allí. */
@Composable
private fun SchoolMoreButton(ui: SchoolDetailUi, models: SchoolDetailModels, modifier: Modifier) {
    val presence by models.presence.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    FloatingHeaderIcon(
        CumbreIcons.More, stringResource(R.string.fl_menu), { ui.sheet = DetailSheet.MORE }, modifier.testTag("detail_more"),
        tint = if (presence.here) colors.primary else colors.onSurfaceVariant
    )
}

/** Chat, buscar, procesionaria, caminos y ayuda. */
@Composable
internal fun SchoolMoreSheet(s: SchoolDetailUiState.Success, tab: SchoolTab, ui: SchoolDetailUi, exits: SchoolDetailExits) {
    val guides = LocalGuideController.current
    val alert = s.school.processionaryAlertActive
    val primary = MaterialTheme.colorScheme.primary
    FloatingSheet(s.school.name, { ui.sheet = null }) {
        SheetAction(CumbreIcons.Bubbles, stringResource(R.string.fl_menu_chat), { ui.sheet = null; exits.onOpenSchoolChat(s.school.name) })
        SheetAction(CumbreIcons.Search, stringResource(R.string.fl_search), { ui.sheet = DetailSheet.SEARCH })
        SheetAction(
            Icons.Outlined.BugReport, stringResource(if (alert) R.string.fl_menu_caterpillar_alert else R.string.fl_menu_caterpillar), { ui.sheet = DetailSheet.PROCESSIONARY },
            tint = if (alert) MaterialTheme.colorScheme.error else primary
        )
        if (s.approaches.isNotEmpty()) SheetAction(Icons.AutoMirrored.Outlined.DirectionsWalk, stringResource(R.string.fl_menu_approaches), { ui.sheet = DetailSheet.APPROACHES })
        SheetAction(CumbreIcons.Help, stringResource(com.meteomontana.android.core.ui.R.string.fl_help), {
            ui.sheet = null
            // La primera vez cuenta la pantalla y sigue con la pestaña; luego, solo la pestaña.
            if (!guides.startScreenAndTab("detail", tab.guideKey)) { guides.markUsed("detail"); ui.sheet = DetailSheet.HELP }
        }, Modifier.testTag("detail_help"))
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
