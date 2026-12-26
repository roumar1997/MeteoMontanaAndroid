package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.AscentKey
import com.meteomontana.android.domain.model.gym.BoardEntry
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymAscentKeys
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FullPage
import com.meteomontana.android.ui.screens.detail.ascent.WhenSection
import com.meteomontana.android.ui.screens.profile.EmptyNotice
import com.meteomontana.android.ui.screens.profile.HomeGymViewModel
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuRow
import kotlinx.datetime.toKotlinLocalDate
import java.time.LocalDate

private enum class WorkoutTab { BLOCKS, ROUTES, BOARDS }

/** Dónde se ha entrenado: sin elegir todavía, en un rocódromo o en un board de casa. */
private sealed interface WorkoutPlace {
    data object Unknown : WorkoutPlace
    data object Solo : WorkoutPlace
    data class At(val gym: Gym) : WorkoutPlace
}

/**
 * Apuntar un entreno: qué día, dónde y qué se ha hecho. Sin [gym] sale puesto mi rocódromo, si tengo. Guardar apunta también
 * la vía o el bloque de board que haya a medio poner, para que no se pierda por no pulsar «Añadir».
 */
@Composable
internal fun WorkoutPage(gym: Gym?, onClose: () -> Unit, day: LocalDate = LocalDate.now(), vm: WorkoutViewModel = hiltViewModel(key = "workout"), home: HomeGymViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val mine by home.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<WorkoutPlace>(gym?.let(WorkoutPlace::At) ?: WorkoutPlace.Unknown) }
    val place = if (chosen == WorkoutPlace.Unknown) mine.current?.let(WorkoutPlace::At) ?: chosen else chosen
    var date by remember { mutableStateOf(day) }
    var picking by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(WorkoutTab.BLOCKS) }
    val route = remember { RouteDraft() }
    val board = remember { BoardDraft(vm.angles, BoardKind.KILTER) }
    val gymId = when (place) { is WorkoutPlace.At -> place.gym.id; WorkoutPlace.Solo -> GymSession.NO_GYM; WorkoutPlace.Unknown -> null }
    LaunchedEffect(Unit) { vm.reset() }
    LaunchedEffect(gymId, date) { if (gymId != null) vm.open(gymId, date.toKotlinLocalDate()) }
    val pending = (if (route.key != null) 1 else 0) + (board.input?.reps ?: 0)
    val total = state.total + pending
    FullPage(stringResource(R.string.gv_log), onClose, footer = {
        val label = if (total == 0 && state.hadAscents) stringResource(R.string.wk_remove_all) else if (total > 0) stringResource(R.string.wk_save_n, total) else stringResource(R.string.dy_save)
        WideButton(label, {
            vm.save(route.key, board.input) { board.next(); onClose() }
        }, Modifier.fillMaxWidth(), enabled = gymId != null && !state.saving && (total > 0 || state.hadAscents))
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WhenSection(date, remember { LocalDate.now() }) { date = it }
            MenuCard {
                when (place) {
                    is WorkoutPlace.At -> MenuRow(CumbreIcons.House, place.gym.name, { picking = true }, detail = place.gym.city.ifBlank { null })
                    WorkoutPlace.Solo -> MenuRow(CumbreIcons.Grid, stringResource(R.string.wk_solo), { picking = true }, detail = stringResource(R.string.wk_solo_detail))
                    WorkoutPlace.Unknown -> MenuRow(CumbreIcons.House, stringResource(R.string.wk_pick), { picking = true }, detail = stringResource(R.string.wk_pick_detail))
                }
            }
            when (place) {
                is WorkoutPlace.At -> {
                    WorkoutTabs(state.log.ascents, tab) { tab = it }
                    when (tab) {
                        WorkoutTab.BLOCKS -> BlockFields(place.gym, state.log.ascents, vm::adjust)
                        WorkoutTab.ROUTES -> RouteTab(route, state, vm)
                        WorkoutTab.BOARDS -> BoardTab(board, state, vm)
                    }
                }
                WorkoutPlace.Solo -> BoardTab(board, state, vm)
                WorkoutPlace.Unknown -> EmptyNotice(CumbreIcons.House, stringResource(R.string.wk_where), stringResource(R.string.wk_where_note))
            }
            LoadNote(state.load)
            state.failure?.let { SheetNote(stringResource(R.string.dy_save_failed, it)) }
        }
    }
    if (picking) GymPickerPage({ picking = false; chosen = WorkoutPlace.At(it) }, { picking = false }, onSoloBoard = { picking = false; chosen = WorkoutPlace.Solo })
}

/** Mientras llega lo que ya había ese día, o si no se ha podido traer. */
@Composable
private fun LoadNote(load: DayLoad) = when (load) {
    DayLoad.LOADING -> SheetNote(stringResource(R.string.pf_loading))
    DayLoad.MISSING -> SheetNote(stringResource(R.string.wk_day_missing))
    DayLoad.READY -> Unit
}

@Composable
private fun WorkoutTabs(ascents: List<GymAscent>, tab: WorkoutTab, onPick: (WorkoutTab) -> Unit) {
    @Composable
    fun label(name: Int, items: List<GymAscent>): String = items.sumOf { it.count }.let { n -> if (n > 0) stringResource(R.string.dy_count, stringResource(name), n) else stringResource(name) }
    FloatingSegmented(
        listOf(
            FloatingSegment(WorkoutTab.BLOCKS, label(R.string.pf_boulders, GymAscentKeys.blocks(ascents))),
            FloatingSegment(WorkoutTab.ROUTES, label(R.string.pf_routes, GymAscentKeys.routes(ascents))),
            FloatingSegment(WorkoutTab.BOARDS, label(R.string.pf_boards, ascents.boards()))
        ), tab, onPick, Modifier.fillMaxWidth()
    )
}

private fun List<GymAscent>.boards(): List<GymAscent> = filter { GymAscentKeys.parse(it.key) is AscentKey.Board }

@Composable
private fun RouteTab(d: RouteDraft, state: WorkoutState, vm: WorkoutViewModel) {
    RouteFields(d)
    AddMore(d.key != null) { d.key?.let { vm.adjust(it, 1) }; d.clear() }
    AddedCard(GymAscentKeys.routes(state.log.ascents), state.log, vm::adjust)
}

@Composable
private fun BoardTab(d: BoardDraft, state: WorkoutState, vm: WorkoutViewModel) {
    BoardFields(d, vm, state.suggestions)
    AddMore(d.input != null) { d.input?.let(vm::addBoard); d.next() }
    AddedCard(state.log.ascents.boards(), state.log, vm::adjust)
}

@Composable
private fun AddMore(enabled: Boolean, onClick: () -> Unit) =
    WideButton(stringResource(R.string.wk_add_more), onClick, Modifier.fillMaxWidth().padding(top = 4.dp), look = WideButtonLook.Soft, enabled = enabled, icon = CumbreIcons.Plus)

/** Un solo bloque de un tablero, sin rocódromo; o, con [entry], el de un día que se corrige. */
@Composable
internal fun BoardBlockPage(kind: BoardKind, entry: BoardEntry?, onClose: () -> Unit, vm: WorkoutViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var date by remember { mutableStateOf(entry?.let { LocalDate.parse(it.date) } ?: today) }
    val draft = remember { BoardDraft(vm.angles, kind) }
    LaunchedEffect(Unit) { vm.reset() }
    if (entry == null) LaunchedEffect(date) { vm.open(GymSession.NO_GYM, date.toKotlinLocalDate()) }
    else {
        LaunchedEffect(entry) { vm.openEntry(entry) }
        LaunchedEffect(state.editing) { state.editing?.let(draft::fill) }
    }
    FullPage(stringResource(if (entry == null) R.string.bd_add_in else R.string.bd_edit_in, boardName(kind)), onClose, footer = {
        WideButton(stringResource(if (state.saving) R.string.dy_saving else R.string.dy_save), {
            val input = draft.input ?: return@WideButton
            if (entry == null) vm.save(null, input) { draft.next(); onClose() } else state.editing?.let { vm.saveEntry(it, date.toKotlinLocalDate(), input, onClose) }
        }, Modifier.fillMaxWidth(), enabled = draft.input != null && !state.saving && (entry == null || state.editing != null))
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (entry == null) SheetNote(stringResource(R.string.wk_solo_lead))
            WhenSection(date, today) { date = it }
            BoardFields(draft, vm, state.suggestions, fixed = true)
            LoadNote(state.load)
            state.failure?.let { SheetNote(stringResource(R.string.dy_save_failed, it)) }
        }
    }
}
