package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.ui.presence.PresencePeopleSheet
import com.meteomontana.android.ui.presence.PresenceUiState
import com.meteomontana.android.ui.presence.rememberPresenceToggle
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Approach
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.ui.components.HelpSheet
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.ProcessionaryInfoSheet
import com.meteomontana.android.ui.components.RestrictionsSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.summaryLine
import com.meteomontana.android.ui.guide.LocalGuideController
import com.meteomontana.android.ui.screens.schools.map.MapAspectSheet
import com.meteomontana.android.ui.screens.schools.map.MapLayersSheet
import com.meteomontana.android.ui.screens.schools.map.MapPlaceSheet
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.share.shareSchoolAsImage

/** Todas las hojas de la ficha: la que toque según [SchoolDetailUi.sheet], y la del sector o parking tocado. */
@Composable
internal fun SchoolDetailSheets(
    s: SchoolDetailUiState.Success,
    ui: SchoolDetailUi,
    models: SchoolDetailModels,
    tab: SchoolTab,
    user: UserLocation?,
    hours: List<SectorHours>,
    exits: SchoolDetailExits
) {
    val close = { ui.sheet = null }
    ui.map.place?.let { place ->
        MapPlaceSheet(ui.map, place, s.blocks, user, hours.firstOrNull { it.sectorId == place.id }, approachTo(s.approaches, place.id)) { ui.following = it }
    }
    FotosOfflineDialogs(
        oferta = s.ofertaFotosOffline, progreso = s.descargaFotos, fallidas = s.fotosOfflineFallidas,
        onDescargar = models.detail::descargarFotosOffline, onRechazar = models.detail::rechazarFotosOffline, onCerrarAviso = models.detail::limpiarAvisoFotos
    )
    val presence by models.presence.state.collectAsStateWithLifecycle()
    val toggleHere = rememberPresenceToggle(presence, models.presence)
    when (ui.sheet) {
        DetailSheet.MENU -> SchoolMenuSheet(s, ui, models, tab, exits, presence, toggleHere)
        DetailSheet.GRADE -> {
            val state by models.blocks.state.collectAsStateWithLifecycle()
            SchoolGradeSheet(state, s.blocks, models.blocks, { block, line -> close(); ui.map.stoneLine = line.name; ui.map.stone = block }, close)
        }
        DetailSheet.LAYERS -> MapLayersSheet(ui.map, close)
        DetailSheet.ASPECT -> {
            val all by models.aspects.orientations.collectAsStateWithLifecycle()
            val selected by models.aspects.selected.collectAsStateWithLifecycle()
            MapAspectSheet(all, selected, models.aspects::select, close)
        }
        DetailSheet.PEOPLE -> PresencePeopleSheet(presence.people, models.myUid, close) { uid -> close(); exits.onOpenChat(uid, "") }
        DetailSheet.APPROACHES -> ApproachListSheet(s.approaches, close) { close(); ui.following = it }
        DetailSheet.SEARCH -> SchoolViaSearchDialog(s.blocks, models.detail, onPicked = close, onDismiss = close)
        DetailSheet.HELP -> HelpSheet(topicKey = "detail", onDismiss = close)
        DetailSheet.PROCESSIONARY -> ProcessionaryInfoSheet(
            hasKnownProcessionary = s.school.hasKnownProcessionary, alertActive = s.school.processionaryAlertActive,
            activeNowSet = s.school.processionaryActiveNowSet, onConfirm = models.detail::confirmProcessionary, onRetract = models.detail::retractProcessionary,
            onActiveNow = models.detail::reportProcessionaryActiveNow, onClearActiveNow = models.detail::clearProcessionaryActiveNow, onDismiss = close
        )
        DetailSheet.RESTRICTIONS -> LocalSchoolRestrictions.current?.let { RestrictionsSheet(it.restrictions.active, s.blocks, onDismiss = close) }
        null -> Unit
    }
}

/** El camino comprobado, si lo hay; si no, cualquiera que llegue allí. */
private fun approachTo(all: List<Approach>, id: String): Approach? = all.filter { it.toBlockId == id }.let { l -> l.firstOrNull { it.isVerified } ?: l.firstOrNull() }

@Composable
private fun SchoolMenuSheet(
    s: SchoolDetailUiState.Success, ui: SchoolDetailUi, models: SchoolDetailModels, tab: SchoolTab, exits: SchoolDetailExits,
    presence: PresenceUiState, onToggleHere: () -> Unit
) {
    val context = LocalContext.current
    val guides = LocalGuideController.current
    val school = s.school
    fun go(next: DetailSheet? = null, action: () -> Unit = {}) { ui.sheet = next; action() }
    FloatingSheet(school.name, { ui.sheet = null }) {
        SheetAction(CumbreIcons.Bubbles, stringResource(R.string.fl_menu_chat), { go { exits.onOpenSchoolChat(school.name) } })
        SheetAction(CumbreIcons.Pin, stringResource(if (presence.here) R.string.fl_menu_leave else R.string.fl_menu_here),
            { go { onToggleHere() } },
            detail = presence.people.size.takeIf { it > 0 }?.let { stringResource(R.string.fl_here_now, it) })
        SheetAction(CumbreIcons.Directions, stringResource(R.string.fl_menu_directions), { go { openDirections(context, school.lat, school.lon) } })
        if (s.approaches.isNotEmpty()) SheetAction(Icons.AutoMirrored.Outlined.DirectionsWalk, stringResource(R.string.fl_menu_approaches),
            { go(DetailSheet.APPROACHES) }, detail = "${s.approaches.size}")
        SheetAction(CumbreIcons.Share, stringResource(R.string.fl_menu_share), {
            go {
                // Con el tiempo, una imagen; sin él (o si la imagen falla), el texto.
                val image = s.forecast?.let { f -> runCatching { shareSchoolAsImage(context, school, f) }.isSuccess } ?: false
                if (!image) shareSchool(context, school, s.forecast)
            }
        })
        SheetAction(
            if (s.isSavedOffline) Icons.Outlined.DownloadDone else CumbreIcons.Download,
            stringResource(if (s.isSavedOffline) R.string.fl_menu_saved else R.string.fl_menu_save), { go { models.detail.toggleSaveOffline() } },
            detail = s.descargaFotos?.let { "${(it * 100).toInt()} %" }
        )
        SheetAction(Icons.Outlined.BugReport, stringResource(if (school.processionaryAlertActive) R.string.fl_menu_caterpillar_alert else R.string.fl_menu_caterpillar),
            { go(DetailSheet.PROCESSIONARY) }, tint = if (school.processionaryAlertActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        SheetAction(CumbreIcons.Help, stringResource(com.meteomontana.android.core.ui.R.string.fl_help), {
            // La primera vez cuenta la pantalla y sigue con la pestaña; luego, solo la pestaña.
            if (guides.startScreenAndTab("detail", tab.guideKey)) go() else { guides.markUsed("detail"); go(DetailSheet.HELP) }
        })
    }
}

@Composable
private fun ApproachListSheet(all: List<Approach>, onDismiss: () -> Unit, onFollow: (Approach) -> Unit) {
    FloatingSheet(stringResource(R.string.fl_menu_approaches), onDismiss) {
        all.forEach { a -> SheetAction(Icons.AutoMirrored.Outlined.DirectionsWalk, a.name ?: stringResource(R.string.approaches_default_name), { onFollow(a) }, detail = summaryLine(a)) }
    }
}
