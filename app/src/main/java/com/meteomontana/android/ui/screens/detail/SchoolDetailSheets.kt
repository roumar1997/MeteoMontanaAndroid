package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.ui.presence.PresencePeopleSheet
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.meteomontana.android.ui.screens.schools.map.MapAspectSheet
import com.meteomontana.android.ui.screens.schools.map.MapLayersSheet
import com.meteomontana.android.ui.screens.schools.map.MapPlaceSheet

/** Todas las hojas de la ficha: la que toque según [SchoolDetailUi.sheet], y la del sector o parking tocado. */
@Composable
internal fun SchoolDetailSheets(
    s: SchoolDetailUiState.Success,
    tab: SchoolTab,
    ui: SchoolDetailUi,
    models: SchoolDetailModels,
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
    when (ui.sheet) {
        DetailSheet.OFFLINE -> OfflineSheet(s, models.detail, close)
        DetailSheet.GRADE -> {
            val state by models.blocks.state.collectAsStateWithLifecycle()
            SchoolGradeSheet(state, s.blocks, models.blocks, { block, line -> close(); ui.map.stoneLine = line.id; ui.map.stone = block }, close)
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
        DetailSheet.MORE -> SchoolMoreSheet(s, tab, ui, exits)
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
private fun ApproachListSheet(all: List<Approach>, onDismiss: () -> Unit, onFollow: (Approach) -> Unit) {
    FloatingSheet(stringResource(R.string.fl_menu_approaches), onDismiss) {
        all.forEach { a -> SheetAction(Icons.AutoMirrored.Outlined.DirectionsWalk, a.name ?: stringResource(R.string.approaches_default_name), { onFollow(a) }, detail = "${stringResource(if (a.isVerified) R.string.apr_verified else R.string.apr_unverified)} · ${summaryLine(a)}".removeSuffix(" · ")) }
    }
}
