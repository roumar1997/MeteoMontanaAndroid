package com.meteomontana.android.ui.screens.meetups

import androidx.lifecycle.compose.LifecycleResumeEffect
import com.meteomontana.android.ui.components.floating.floatingCard
import androidx.compose.foundation.layout.Box
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.MeetupTitle
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupGearStatus
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.ui.components.SkeletonCard
import com.meteomontana.android.ui.components.SkeletonList
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.EditGearDialog
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.share.shareMeetup
import com.meteomontana.android.ui.theme.Sans

/** A dónde se sale desde una quedada. */
data class MeetupExits(
    val onBack: () -> Unit, val onChat: (String) -> Unit, val onSchool: (String) -> Unit, val onGym: (Long) -> Unit,
    val onProfile: (String) -> Unit, val onEditProfile: () -> Unit
)

/** La hoja abierta encima de la ficha: como mucho una. */
private sealed interface MeetupSheet {
    data object Gear : MeetupSheet
    data object Description : MeetupSheet
    data object Report : MeetupSheet
    data object Leave : MeetupSheet
    data object Delete : MeetupSheet
    data class Kick(val member: MeetupMember) : MeetupSheet
}

/** Una quedada por dentro: dónde, cuándo, qué material hay o falta y quién va. */
@Composable
fun MeetupDetailScreen(meetupId: String, exits: MeetupExits, viewModel: MeetupsViewModel = hiltViewModel()) {
    val state by viewModel.detailState.collectAsStateWithLifecycle()
    val genderGate by viewModel.genderGate.collectAsStateWithLifecycle()
    val scores by viewModel.dayScores.collectAsStateWithLifecycle()
    val myGear by viewModel.myMochila.collectAsStateWithLifecycle()
    val myUid = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<MeetupSheet?>(null) }

    LaunchedEffect(meetupId) { viewModel.loadMeetup(meetupId) }
    // Al volver de Editar perfil, el género y la mochila ya son otros.
    LifecycleResumeEffect(Unit) { viewModel.refreshMe(); viewModel.refreshDetail(); onPauseOrDispose {} }
    LaunchedEffect(state.gone) { if (state.gone) exits.onBack() }
    LaunchedEffect(state.meetup?.schoolId, state.meetup?.days) {
        val m = state.meetup ?: return@LaunchedEffect
        if (m.schoolId.isNotBlank() && m.days.isNotEmpty()) viewModel.loadMeetupDayScores(m.schoolId, m.days.toSet())
    }
    LaunchedEffect(state.error) {
        val error = state.error ?: return@LaunchedEffect
        if (state.meetup != null) { Toast.makeText(context, error, Toast.LENGTH_LONG).show(); viewModel.clearError() }
    }
    if (genderGate) GenderGateDialog(onEditProfile = exits.onEditProfile, onDismiss = viewModel::clearGenderGate)

    val meetup = state.meetup?.let { MeetupGearStatus.withMochilas(it, mapOf(myUid to myGear)) }
    if (meetup == null) {
        FloatingPage(stringResource(R.string.meetup_detail_title), exits.onBack) {
            if (state.isLoading) SkeletonList(count = 3, dividers = false) { Box(Modifier.padding(bottom = 10.dp).floatingCard()) { SkeletonCard() } }
            else if (state.error != null) PageCard {
                SheetNote(stringResource(R.string.meetup_detail_screen_v2_no_se_pudo_cargar_la))
                FloatingTextButton(stringResource(R.string.common_retry)) { viewModel.loadMeetup(meetupId) }
            }
        }
        return
    }
    val mine = meetup.creatorUid == myUid
    val inside = mine || meetup.joined
    FloatingPage(
        MeetupTitle.own(meetup.name, meetup.placeName ?: meetup.schoolName) ?: stringResource(R.string.meetup_detail_title), exits.onBack,
        actions = {
            FloatingHeaderIcon(CumbreIcons.Share, stringResource(com.meteomontana.android.core.ui.R.string.common_share), {
                shareMeetup(context, meetup.name, meetup.placeName ?: meetup.schoolName, meetup.days, state.inviteLink)
            })
            if (!mine) FloatingHeaderIcon(CumbreIcons.Flag, stringResource(R.string.common_report), { sheet = MeetupSheet.Report })
        },
        footer = { MeetupFooter(meetup, mine, state, viewModel, exits.onChat) { sheet = MeetupSheet.Leave } }
    ) {
        MeetupPhoto(meetup)
        MeetupPlaceCard(meetup, viewModel.distanceToMeetup(meetup), meetup.days.firstNotNullOfOrNull { scores[it] }, onOpen = {
            meetup.gymId?.let(exits.onGym) ?: exits.onSchool(meetup.schoolId)
        }, onDirections = { lat, lon -> openDirections(context, lat, lon) }, spot = viewModel.spotOf(meetup))
        MeetupWhenCard(meetup, scores)
        MeetupDescriptionCard(meetup.description, editable = mine) { sheet = MeetupSheet.Description }
        MeetupGearCard(meetup, inside) { sheet = MeetupSheet.Gear }
        MeetupPeopleCard(meetup, myUid, onProfile = exits.onProfile, onKick = { m: MeetupMember -> sheet = MeetupSheet.Kick(m) }.takeIf { mine })
        if (mine) Text(
            stringResource(R.string.meetup_detail_delete), Modifier.fillMaxWidth().clickable { sheet = MeetupSheet.Delete }.padding(12.dp),
            color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center
        )
    }
    MeetupSheets(sheet, meetup, myUid, viewModel, exits.onBack) { sheet = null }
}

/** Apuntarse, o el chat y salir si ya se está dentro. */
@Composable
private fun MeetupFooter(
    meetup: Meetup, mine: Boolean, state: MeetupDetailUiState, viewModel: MeetupsViewModel, onChat: (String) -> Unit, onLeave: () -> Unit
) {
    val gender by viewModel.myGender.collectAsStateWithLifecycle()
    when {
        mine || meetup.joined -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!mine) WideButton(
                stringResource(R.string.fl_meetup_leave), onLeave, Modifier.weight(1f), WideButtonLook.Soft, enabled = !state.leaving
            )
            if (meetup.conversationId.isNotBlank()) WideButton(
                stringResource(R.string.fl_meetup_chat), { onChat(meetup.conversationId) }, Modifier.weight(1f), icon = CumbreIcons.Bubbles
            )
        }
        meetup.isFull -> WideButton(stringResource(R.string.fl_meetup_is_full), {}, Modifier.fillMaxWidth(), WideButtonLook.Soft, enabled = false)
        meetup.privacy == "WOMEN" && gender != "WOMAN" -> SheetNote(stringResource(R.string.meetup_detail_screen_solo_pueden_unirse_personas))
        else -> WideButton(
            stringResource(if (state.joining) R.string.fl_meetup_joining else R.string.fl_meetup_join), { viewModel.join(meetup.id) }, Modifier.fillMaxWidth(),
            enabled = !state.joining, icon = CumbreIcons.Plus
        )
    }
}

@Composable
private fun MeetupSheets(sheet: MeetupSheet?, meetup: Meetup, myUid: String, viewModel: MeetupsViewModel, onDeleted: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val reported = stringResource(R.string.meetup_detail_report_done)
    when (sheet) {
        null -> Unit
        MeetupSheet.Gear -> EditGearDialog(
            discipline = meetup.discipline, gym = meetup.isGymMeetup, placeName = meetup.placeName ?: meetup.schoolName, members = meetup.members, myUid = myUid,
            currentGearJson = meetup.members.firstOrNull { it.uid == myUid }?.gearJson, onDismiss = close,
            onSave = { viewModel.updateMyGear(meetup.id, it); close() }
        )
        MeetupSheet.Description -> EditDescriptionSheet(meetup.description.orEmpty(), close) { viewModel.updateDescription(meetup.id, it.ifBlank { null }); close() }
        MeetupSheet.Report -> ReportMeetupSheet(close) { reason ->
            viewModel.report(meetup.id, meetup.creatorUid, reason, null, onSuccess = { Toast.makeText(context, reported, Toast.LENGTH_SHORT).show() })
            close()
        }
        MeetupSheet.Leave -> ConfirmSheet(
            stringResource(R.string.meetup_detail_screen_v2_salir_de_la_quedada), stringResource(R.string.meetup_detail_screen_seguro_que_quieres_salir),
            stringResource(R.string.fl_meetup_leave), { viewModel.leave(meetup.id) }, close
        )
        MeetupSheet.Delete -> ConfirmSheet(
            stringResource(R.string.meetup_detail_delete), stringResource(R.string.meetup_detail_delete_confirm),
            stringResource(R.string.meetup_detail_screen_v2_eliminar), { viewModel.deleteMeetup(meetup.id, onDeleted) }, close
        )
        is MeetupSheet.Kick -> ConfirmSheet(
            stringResource(R.string.meetup_detail_screen_v2_expulsar_participante),
            stringResource(R.string.meetup_detail_screen_v2_expulsar_a_1_s, sheet.member.displayName ?: sheet.member.username ?: ""),
            stringResource(R.string.meetup_detail_kick), { viewModel.kick(meetup.id, sheet.member.uid) }, close
        )
    }
}
