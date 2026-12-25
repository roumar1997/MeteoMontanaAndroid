package com.meteomontana.android.ui.screens.submissions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.meteomontana.android.domain.usecase.contributions.ProposalCard
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.screens.PageLabel
import com.meteomontana.android.ui.screens.detail.DraftRef
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.model.Submission
import com.meteomontana.android.domain.usecase.contributions.ProposalType
import com.meteomontana.android.ui.components.EmptyState
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.meetups.MeetupTag
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor

/** A dónde lleva tocar una propuesta. */
class ProposalExits(val onSchool: (schoolId: String, blockId: String?) -> Unit, val onDraft: (schoolId: String, DraftRef) -> Unit)

/** Lo que está sin enviar en este móvil y, debajo, todo lo que he propuesto, lo más nuevo primero: qué es, qué cambia y cómo va. */
@Composable
fun MySubmissionsScreen(onBack: () -> Unit, exits: ProposalExits) = MySubmissions(onBack, exits, hiltViewModel(), hiltViewModel())

@Composable
private fun MySubmissions(onBack: () -> Unit, exits: ProposalExits, viewModel: MySubmissionsViewModel, unsent: UnsentViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val halfDone by unsent.halfDone.collectAsStateWithLifecycle()
    val waiting by unsent.waiting.collectAsStateWithLifecycle()
    // También al volver de seguir una: puede haberse enviado o cambiado.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { unsent.refresh() }
    // Lo que acaba de salir de la cola ya está en el servidor.
    val before = remember { mutableStateOf(waiting.size) }
    LaunchedEffect(waiting.size) { if (waiting.size < before.value) viewModel.load(); before.value = waiting.size }
    val nothingHere = halfDone.isEmpty() && waiting.isEmpty()
    FloatingPage(stringResource(R.string.sb_my_proposals), onBack) {
        UnsentSections(halfDone, waiting, unsent) { school, draft -> exits.onDraft(school, draft.ref) }
        when (val s = state) {
            MySubmissionsUiState.Loading -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator() }
            is MySubmissionsUiState.Error -> Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Text(s.message, color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
                WideButton(stringResource(R.string.sb_retry), viewModel::load)
            }
            is MySubmissionsUiState.Success -> {
                if (s.all.isEmpty()) { if (nothingHere) EmptyState(CumbreIcons.Pin, stringResource(R.string.submissions_empty_proposals), stringResource(R.string.submissions_empty_message)) }
                else {
                    if (!nothingHere) PageLabel(stringResource(R.string.pp_sent), Modifier.padding(start = 4.dp))
                    Row(Modifier.fillMaxWidth().floatingCard().padding(14.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                        Text("${s.all.size}", color = MaterialTheme.colorScheme.onBackground, style = rowTitle(28))
                        Text(pluralStringResource(R.plurals.ac_contributions, s.all.size), Modifier.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
                    }
                }
                s.all.forEach { ProposalRow(it, exits.onSchool) }
            }
        }
    }
}

/** Una propuesta, sea una escuela nueva o un cambio dentro de una que ya existe. */
internal sealed interface Proposal {
    val status: String
    val createdAt: String?
    val reason: String?

    data class NewSchool(val value: Submission) : Proposal {
        override val status get() = value.status
        override val createdAt get() = value.createdAt
        override val reason get() = value.reviewReason
    }

    data class Change(val value: Contribution, val card: ProposalCard) : Proposal {
        override val status get() = value.status
        override val createdAt get() = value.createdAt
        override val reason get() = value.reviewReason
    }
}

@Composable
private fun ProposalRow(p: Proposal, onOpen: (schoolId: String, blockId: String?) -> Unit) {
    val open: (() -> Unit)? = when (p) {
        is Proposal.Change -> { { onOpen(p.value.schoolId, p.card.blockId) } }
        // Una escuela propuesta solo se puede abrir cuando ya existe.
        is Proposal.NewSchool -> p.value.createdSchoolId?.let { id -> { onOpen(id, null) } }
    }
    ProposalCardRow((p as? Proposal.Change)?.card?.photo, proposalIcon(p), open) {
        RowTitle(proposalTitle(p))
        proposalFacts(p)?.let { RowNote(it) }
        proposalPlace(p).takeIf { it.isNotEmpty() }?.let { RowNote(it) }
        p.reason?.takeIf { it.isNotBlank() }?.let {
            Text(stringResource(R.string.my_submissions_screen_v2_motivo_1_s, it), color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusTag(p.status)
            p.createdAt?.let { Text(relativeTime(it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.sp)) }
        }
    }
}

@Composable
private fun StatusTag(status: String) = when (status) {
    "APPROVED" -> MeetupTag(stringResource(R.string.w_approved), okColor(), okColor().copy(alpha = 0.15f))
    "REJECTED" -> MeetupTag(stringResource(R.string.w_rejected), MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
    else -> MeetupTag(stringResource(R.string.w_pending), onSoftTerraColor(), softTerraColor())
}

private fun proposalIcon(p: Proposal): ImageVector = when (p) {
    is Proposal.NewSchool -> CumbreIcons.Plus
    is Proposal.Change -> typeIcon(p.card.type)
}

internal fun typeIcon(type: ProposalType): ImageVector = if (type.isCorrection) CumbreIcons.Pencil else CumbreIcons.Pin

@Composable
private fun proposalTitle(p: Proposal): String = when (p) {
    is Proposal.NewSchool -> stringResource(R.string.sb_type_school)
    is Proposal.Change -> if (p.card.type == ProposalType.Lines) changesIn(p.card.target) else stringResource(p.card.type.label)
}

/** Qué cambia: las líneas, el nombre nuevo o cuánto se mueve. */
@Composable
private fun proposalFacts(p: Proposal): String? {
    val card = (p as? Proposal.Change)?.card ?: return null
    val target = card.target?.takeIf { card.type != ProposalType.Lines }?.let { stoneName(it) }
    val lines = card.lines.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.pr_lines_count, it, it) }
    val names = card.lineNames.take(3).joinToString(", ").takeIf { it.isNotEmpty() }
    val change = when {
        card.newName != null -> if (card.target != null || card.type == ProposalType.Name) stringResource(R.string.pp_new_name, card.newName.orEmpty()) else card.newName
        card.movedMeters != null -> stringResource(R.string.pp_moved, card.movedMeters ?: 0)
        lines != null -> if (names == null) lines else "$lines: $names" + if (card.lineNames.size > 3) "…" else ""
        else -> null
    }
    return listOfNotNull(target, change).distinct().joinToString(" · ").takeIf { it.isNotEmpty() }
}

/** Dónde está. */
private fun proposalPlace(p: Proposal): String = when (p) {
    is Proposal.NewSchool -> listOfNotNull(p.value.proposedName, p.value.proposedRegion)
    is Proposal.Change -> listOf(p.value.schoolName)
}.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")

internal val ProposalType.label: Int
    get() = when (this) {
        ProposalType.Stone -> R.string.my_submissions_screen_v3_piedra_nueva
        ProposalType.Lines -> R.string.sb_type_lines
        ProposalType.Line -> R.string.sb_type_line
        ProposalType.Parking -> R.string.pr_new_parking
        ProposalType.Sector -> R.string.pr_new_sector
        ProposalType.Position -> R.string.pr_fix_position
        ProposalType.Name -> R.string.pr_fix_name
        ProposalType.PlaceName -> R.string.pr_place_name_fixed
        ProposalType.Style -> R.string.pr_fix_style
        ProposalType.InSector -> R.string.sb_type_in_sector
        ProposalType.Other -> R.string.sb_type_other
    }
