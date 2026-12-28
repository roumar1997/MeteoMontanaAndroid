package com.meteomontana.android.ui.screens.detail

import androidx.compose.ui.platform.LocalContext
import com.meteomontana.android.ui.components.BubbleRoom
import com.meteomontana.android.ui.screens.share.SchoolSharePage
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.TodayStage
import com.meteomontana.android.ui.presence.PlacePresenceViewModel
import com.meteomontana.android.domain.model.presence.PresencePlace
import androidx.compose.foundation.lazy.LazyListState
import com.meteomontana.android.ui.screens.detail.guide.GuideActions
import com.meteomontana.android.ui.screens.detail.guide.GuidePage
import com.meteomontana.android.ui.screens.detail.guide.GuideSectorPage
import com.meteomontana.android.ui.screens.detail.guide.hoursOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.model.Approach
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.util.isStone
import com.meteomontana.android.ui.components.LocalSheetChrome
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.OrientationFilterViewModel
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.MapInsets
import com.meteomontana.android.ui.components.floating.StatusBarShade
import com.meteomontana.android.ui.components.rememberUserLocation
import com.meteomontana.android.ui.screens.approach.ApproachFollowScreen
import com.meteomontana.android.ui.screens.schools.map.MapOverlays
import com.meteomontana.android.ui.screens.schools.map.PointedStoneCard
import com.meteomontana.android.ui.screens.propose.PlacingBar
import com.meteomontana.android.ui.screens.propose.placingStep
import com.meteomontana.android.ui.screens.propose.wallEditStep
import com.meteomontana.android.ui.screens.schools.map.ProposalFlow
import com.meteomontana.android.ui.screens.schools.map.rememberMoveSender
import com.meteomontana.android.ui.screens.schools.map.SchoolMapCanvas
import com.meteomontana.android.ui.screens.schools.map.SchoolMapState
import com.meteomontana.android.ui.screens.schools.map.StoneFlows
import com.meteomontana.android.ui.screens.schools.map.rememberSchoolMapState

/** Qué hoja hay abierta encima de la ficha. */
internal enum class DetailSheet { OFFLINE, GRADE, LAYERS, ASPECT, PEOPLE, APPROACHES, SEARCH, HELP, MORE, PROCESSIONARY, RESTRICTIONS }

/** Lo que comparten las piezas de la ficha: pestaña, hoja abierta y viento. */
@Stable
internal class SchoolDetailUi(val map: SchoolMapState) {
    var sheet by mutableStateOf<DetailSheet?>(null)
    var following by mutableStateOf<Approach?>(null)
    var sharing by mutableStateOf(false)
    /** Por dónde se iba leyendo la guía. */
    val guideList = LazyListState()
}

/** Los datos y modelos de la ficha, juntos para no pasar ocho parámetros a cada pieza. */
internal class SchoolDetailModels(
    val detail: SchoolDetailViewModel,
    val blocks: SchoolBlocksViewModel,
    val aspects: OrientationFilterViewModel,
    val presence: PlacePresenceViewModel,
    val myUid: String?
)

@Composable
private fun rememberModels(detail: SchoolDetailViewModel, schoolId: String, schoolName: String): Pair<SchoolDetailModels, List<SectorHours>> {
    val blocks: SchoolBlocksViewModel = hiltViewModel()
    val aspects: OrientationFilterViewModel = hiltViewModel()
    val presence: PlacePresenceViewModel = hiltViewModel()
    val hours: SectorHoursViewModel = hiltViewModel()
    val myUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    LaunchedEffect(schoolId) { aspects.load(schoolId); hours.load(schoolId) }
    LaunchedEffect(schoolId, myUid) { presence.load(PresencePlace.School(schoolId), schoolName) }
    val sectors by hours.sectors.collectAsStateWithLifecycle()
    return remember(detail, myUid) { SchoolDetailModels(detail, blocks, aspects, presence, myUid) } to sectors.orEmpty()
}

@Composable
internal fun SchoolDetailContent(s: SchoolDetailUiState.Success, viewModel: SchoolDetailViewModel, exits: SchoolDetailExits) {
    val (models, hours) = rememberModels(viewModel, s.school.id, s.school.name)
    val map = rememberSchoolMapState()
    val ui = remember(map) { SchoolDetailUi(map) }
    var tab by rememberSaveable { mutableStateOf(SchoolTab.MAP) }
    var stage by rememberSaveable { mutableStateOf(TodayStage.HOURS) }
    var windOn by rememberSaveable { mutableStateOf(true) }
    val user = rememberUserLocation()
    val guide by models.blocks.state.collectAsStateWithLifecycle()
    val shown = rememberShownBlocks(s.blocks, models)

    val guideActions = rememberGuideActions(s.school, s.blocks, viewModel, models.blocks) { tab = SchoolTab.MAP }

    FollowRequests(s.blocks, models.detail, map) { tab = SchoolTab.MAP }
    LaunchedEffect(map.placing) { if (map.placing) tab = SchoolTab.MAP }
    LaunchedEffect(tab) { if (tab == SchoolTab.NOTES) viewModel.refreshNotes() }
    BackHandler(enabled = tab != SchoolTab.MAP && ui.sheet == null) { tab = SchoolTab.MAP }
    BackHandler(enabled = tab == SchoolTab.MAP && stage == TodayStage.FULL) { stage = TodayStage.HOURS }

    val bars = LocalSheetInsets.current
    val density = LocalDensity.current
    var topHeight by remember { mutableStateOf(0.dp) }
    // Lo que tapan los chips de lado a lado; los botones redondos solo ocupan una esquina.
    var chipsBottom by remember { mutableStateOf(0.dp) }
    var cardHeight by remember { mutableStateOf(0.dp) }
    var height by remember { mutableStateOf(0.dp) }
    val onMap = tab == SchoolTab.MAP
    // Entre los botones del mapa y la tarjeta no siempre cabe la burbuja (pantalla pequeña o letra grande): entonces se esconde.
    val noRoom = height > 0.dp && height - topHeight - cardHeight - bars.bottom < BubbleRoom
    // Con una piedra abierta el mapa está tapado: ni hora en blanco ni burbuja subida.
    ReportChrome(onMap && map.stone == null && !map.editing, cardHeight, expanded = stage == TodayStage.FULL, hidden = map.placing || noRoom, editing = map.editing)

    Box(Modifier.fillMaxSize().onSizeChanged { height = with(density) { it.height.toDp() } }) {
        // Tapado por otra pestaña, el mapa ni se toca ni lo lee el lector de pantalla.
        Box(if (onMap) Modifier else Modifier.clearAndSetSemantics {}) {
            SchoolMapCanvas(map, s.school, shown, user, MapInsets(if (chipsBottom == 0.dp || cardHeight == 0.dp || !onMap) 0.dp else chipsBottom, bars.bottom + cardHeight), Modifier.fillMaxSize())
            MapOverlays(map, s.forecast?.current?.takeIf { windOn && onMap && map.stone == null && !map.placing })
            StatusBarShade()
        }
        if (!onMap) SchoolTabPages(tab, s, models, map, topHeight, exits) {
            GuidePage(models.blocks, s.school.name, hours, ui.guideList, guideActions) { ui.sheet = DetailSheet.GRADE }
        }
        if (map.placing) {
            PlacingOnMap(map, s, user, viewModel, Modifier.align(Alignment.BottomCenter).padding(bottom = bars.bottom + Floating.Gap)
                .onSizeChanged { cardHeight = with(density) { it.height.toDp() } + Floating.Gap })
        } else {
            Column(
                Modifier.fillMaxWidth().onSizeChanged { topHeight = with(density) { it.height.toDp() } }.padding(top = bars.top + 6.dp),
                verticalArrangement = Arrangement.spacedBy(Floating.Gap)
            ) {
                SchoolDetailTop(s, tab, ui, models, exits) { picked -> tab = picked }
                if (onMap) SchoolMapTop(s, guide, ui, models, user, windOn, { windOn = !windOn }, { chipsBottom = with(density) { it.toDp() } }) { place ->
                    if (map.letGo(place, s.blocks)) return@SchoolMapTop
                    if (stage == TodayStage.FULL) stage = TodayStage.HOURS
                    map.goTo(place, s.blocks)
                }
            }
            if (onMap) Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = bars.bottom + Floating.Gap)
                    .onSizeChanged { cardHeight = with(density) { it.height.toDp() } + Floating.Gap },
                verticalArrangement = Arrangement.spacedBy(Floating.Gap)
            ) {
                map.pointed?.let { stone -> PointedStoneCard(stone, onOpen = { map.pointed = null; map.stone = stone }, onClose = { map.pointed = null }) }
                TodayOnMap(s, hours, stage, viewModel::load) { map.handled = true; stage = it }
            }
        }
        OpenSector(guide, hours, models.blocks, guideActions)
    }

    StoneFlows(map, s.blocks, s.school, s.forecast?.current?.score, guide.stoneFilter, viewModel, exits.onMyProposals)
    val context = LocalContext.current
    ProposalFlow(map.proposal, s.school, s.blocks, viewModel, { block, photos -> map.editStone(block, photos, EditBlockDraftStore.load(context, block.id)) }, exits.onMyProposals)
    SchoolDetailSheets(s, tab, ui, models, user, hours, exits)
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    notice?.let { FloatingSheet(s.school.name, viewModel::dismissNotice) { SheetNote(it) } }
    ui.following?.let { a -> ApproachFollowScreen(approach = a, schoolName = s.school.name, onDismiss = { ui.following = null }) }
    if (ui.sharing) SchoolSharePage(s.school, s.forecast) { ui.sharing = false }
}

/** Señalando algo en el mapa: la tarjeta que dice qué tocar. «Atrás» cancela. */
@Composable
private fun PlacingOnMap(map: SchoolMapState, s: SchoolDetailUiState.Success, user: UserLocation?, viewModel: SchoolDetailViewModel, modifier: Modifier) {
    val (sending, sendMove) = rememberMoveSender(map.proposal, viewModel)
    val step = (if (map.edit.tracing) wallEditStep(map.edit) else placingStep(map.proposal, s.blocks, s.school, user, sending, sendMove)) ?: return
    BackHandler(onBack = step.onCancel)
    PlacingBar(step, modifier)
}

/** El sector de la guía que esté abierto, por encima de todo. */
@Composable
private fun OpenSector(guide: SchoolBlocksViewModel.UiState, hours: List<SectorHours>, viewModel: SchoolBlocksViewModel, actions: GuideActions) {
    val sector = remember(guide.all, guide.openSector) { guide.openSector?.let { key -> guide.wholeGuide?.sectors?.firstOrNull { it.key == key } } } ?: return
    GuideSectorPage(sector, hours.hoursOf(sector, guide.overviewBlocks), guide, viewModel, actions)
}

/** Lo que se pinta en el mapa: sitios siempre; piedras, las que cumplen grado, modalidad, beta y orientación. */
@Composable
private fun rememberShownBlocks(blocks: List<Block>, models: SchoolDetailModels): List<Block> {
    val state by models.blocks.state.collectAsStateWithLifecycle()
    val aspects by models.aspects.orientations.collectAsStateWithLifecycle()
    val aspect by models.aspects.selected.collectAsStateWithLifecycle()
    val filter = state.stoneFilter
    return remember(blocks, filter, aspects, aspect) {
        blocks.filter { b -> !b.isStone || (filter.shows(b) && (aspect == null || aspects[b.id] == aspect)) }
    }
}

/** «Ver en el mapa» desde la guía o el buscador: va al sitio y lo señala, sin abrir nada encima. */
@Composable
private fun FollowRequests(blocks: List<Block>, viewModel: SchoolDetailViewModel, map: SchoolMapState, showMap: () -> Unit) {
    val id by viewModel.focusBlockId.collectAsStateWithLifecycle()
    LaunchedEffect(id, map.map, blocks) {
        val target = blocks.firstOrNull { it.id == id } ?: return@LaunchedEffect
        showMap()
        if (map.map == null) return@LaunchedEffect
        map.goTo(target, blocks)
        map.pointed = target.takeIf { it.isStone }
        viewModel.consumeFocusBlock()
    }
}

/** Le dice al armazón si hay mapa bajo el reloj y cuánto tiene que apartarse la burbuja. */
@Composable
private fun ReportChrome(onMap: Boolean, cardHeight: Dp, expanded: Boolean, hidden: Boolean, editing: Boolean) {
    val chrome = LocalSheetChrome.current
    SideEffect {
        chrome.mapBehindClock = onMap
        chrome.bubbleLift = if (onMap) cardHeight else 0.dp
        chrome.bubbleHidden = editing || (onMap && (expanded || hidden))
    }
}
