package com.meteomontana.android.ui.screens.submissions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.model.Submission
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

/** Todo lo que he propuesto, lo más nuevo primero: qué es, en qué escuela y cómo va. */
@Composable
fun MySubmissionsScreen(onBack: () -> Unit, viewModel: MySubmissionsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FloatingPage(stringResource(R.string.sb_my_proposals), onBack) {
        when (val s = state) {
            MySubmissionsUiState.Loading -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator() }
            is MySubmissionsUiState.Error -> Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Text(s.message, color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
                WideButton(stringResource(R.string.sb_retry), viewModel::load)
            }
            is MySubmissionsUiState.Success -> {
                if (s.all.isEmpty()) EmptyState(CumbreIcons.Pin, stringResource(R.string.submissions_empty_proposals), stringResource(R.string.submissions_empty_message))
                else Row(Modifier.fillMaxWidth().floatingCard().padding(14.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                    Text("${s.all.size}", color = MaterialTheme.colorScheme.onBackground, style = rowTitle(28))
                    Text(pluralStringResource(R.plurals.ac_contributions, s.all.size), Modifier.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
                }
                s.all.forEach { ProposalRow(it) }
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

    data class Change(val value: Contribution) : Proposal {
        override val status get() = value.status
        override val createdAt get() = value.createdAt
        override val reason get() = value.reviewReason
    }
}

@Composable
private fun ProposalRow(p: Proposal) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().floatingCard().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(softTerraColor()), contentAlignment = Alignment.Center) {
            Icon(proposalIcon(p), null, Modifier.size(21.dp), tint = onSoftTerraColor())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(proposalTitle(p), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, lineHeight = 19.sp))
            Text(proposalPlace(p), color = muted, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))
            p.reason?.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.my_submissions_screen_v2_motivo_1_s, it), color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusTag(p.status)
                p.createdAt?.let { Text(relativeTime(it), color = muted, style = TextStyle(fontFamily = Sans, fontSize = 12.sp)) }
            }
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
    is Proposal.Change -> if (ProposalType.of(p.value).isCorrection) CumbreIcons.Pencil else CumbreIcons.Pin
}

@Composable
private fun proposalTitle(p: Proposal): String = when (p) {
    is Proposal.NewSchool -> stringResource(R.string.sb_type_school)
    is Proposal.Change -> stringResource(ProposalType.of(p.value).label)
}

/** El nombre de lo propuesto, si lo tiene, y dónde está. */
private fun proposalPlace(p: Proposal): String = when (p) {
    is Proposal.NewSchool -> listOfNotNull(p.value.proposedName, p.value.proposedRegion)
    is Proposal.Change -> listOfNotNull(p.value.name, p.value.schoolName)
}.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")

/** Qué cambia cada propuesta. El servidor usa «BOULDER» para tres cosas distintas, según a qué apunte. */
internal enum class ProposalType(val label: Int, val isCorrection: Boolean = false) {
    Stone(R.string.my_submissions_screen_v3_piedra_nueva), Lines(R.string.sb_type_lines), Line(R.string.sb_type_line, true),
    Parking(R.string.pr_new_parking), Sector(R.string.pr_new_sector), Position(R.string.pr_fix_position, true),
    Name(R.string.pr_fix_name, true), Style(R.string.pr_fix_style, true), InSector(R.string.sb_type_in_sector, true), Other(R.string.sb_type_other);

    companion object {
        fun of(c: Contribution): ProposalType = when (c.type) {
            "BOULDER" -> if (!c.targetLineId.isNullOrBlank()) Line else if (!c.targetBlockId.isNullOrBlank()) Lines else Stone
            "PARKING" -> Parking
            "SECTOR" -> Sector
            "POSITION_CORRECTION" -> Position
            "SCHOOL_NAME_CORRECTION" -> Name
            "SCHOOL_STYLE_CORRECTION" -> Style
            "ASSIGN_SECTOR" -> InSector
            else -> Other
        }
    }
}
