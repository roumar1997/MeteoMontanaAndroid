package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.domain.util.GradeVotes
import com.meteomontana.android.util.CatalogLabels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.GradeSummary
import com.meteomontana.android.domain.model.OrientationSummary
import com.meteomontana.android.domain.util.StoneAspects
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.ui.components.CommunityVoteViewModel
import com.meteomontana.android.ui.components.HeightPromptCard
import com.meteomontana.android.ui.components.HeightVoteGroups
import com.meteomontana.android.ui.components.OrientationVoteContent
import com.meteomontana.android.ui.components.SunStrip
import com.meteomontana.android.ui.components.VoteBars
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.hasHeightData
import com.meteomontana.android.ui.components.heightLabel
import com.meteomontana.android.ui.components.EasyGrade
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans

/** Votar el grado: lo que ha votado la gente, tu altura (una sola vez) y la rejilla. Dudar entre dos = tocar también el de al lado. */
@Composable
internal fun GradeVoteSheet(line: BlockLine, name: String, canVote: Boolean, votes: CommunityVoteViewModel, onDismiss: () -> Unit) {
    val summary = votes.grade.collectAsStateWithLifecycle().value?.takeIf { it.lineId == line.id }
    val myHeight by votes.myHeight.collectAsStateWithLifecycle()
    var picked by remember(summary?.myVote) { mutableStateOf(summary?.myVote) }
    var askHeight by remember { mutableStateOf(false) }
    val enabled = canVote && myHeight != null
    FloatingSheet(stringResource(R.string.fl_which_grade), onDismiss, footer = {
        if (canVote) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val vote = picked
            FloatingTextButton(
                if (vote == null) stringResource(R.string.fl_pick_grade) else stringResource(R.string.fl_vote_this, vote.uppercase()),
                Modifier.fillMaxWidth(), enabled = enabled && vote != null && vote != summary?.myVote
            ) { vote?.let { votes.voteGrade(line.id, it, onDismiss) } }
            if (summary?.myVote != null) Text(
                stringResource(R.string.fl_remove_vote), Modifier.padding(top = 4.dp).clip(CircleShape).clickable(role = Role.Button) { votes.removeGrade(line.id) }.padding(12.dp),
                color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            )
        }
    }) {
        SheetNote(stringResource(if (canVote) R.string.fl_grade_vote_note else R.string.fl_grade_vote_locked, name, (summary?.displayedGrade ?: line.grade)?.uppercase() ?: "?"))
        summary?.let { VotesSoFar(it) }
        if (!canVote) return@FloatingSheet
        if (myHeight == null || askHeight) Box(Modifier.padding(vertical = 8.dp)) { HeightPromptCard(myHeight) { votes.setMyHeight(it); askHeight = false } }
        else Row(verticalAlignment = Alignment.CenterVertically) {
            SheetNote(stringResource(R.string.height_yours, heightLabel(myHeight!!)), Modifier.padding(top = 6.dp))
            Text(
                stringResource(R.string.height_change), Modifier.clip(CircleShape).clickable(role = Role.Button) { askHeight = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            )
        }
        GradeGrid(picked, enabled) { picked = GradeVotes.next(it, picked) }
    }
}

/** Los votos que hay, por altura si se sabe, y el grado de quien lo equipó si no coincide. */
@Composable
private fun VotesSoFar(s: GradeSummary) {
    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.heightSplit != null) SheetNote(stringResource(R.string.grade_split_note))
        if (hasHeightData(s)) HeightVoteGroups(s)
        else if (s.votes.isNotEmpty()) VoteBars(s.votes, s.displayedGrade, s.myVote) { g -> gradeFill(g) }
        s.setterGrade?.takeIf { it != s.displayedGrade }?.let { SheetNote(stringResource(R.string.fl_setter_grade, it.uppercase())) }
    }
}

internal fun gradeFill(grade: String): Color = gradeArgb(grade).let { (argb, _, easy) -> if (easy) EasyGrade else Color(argb.toInt()) }

/** Todos los grados con su color; el elegido (o los dos) queda encendido y el resto se apaga. */
@Composable
internal fun GradeGrid(picked: String?, enabled: Boolean, onPick: (String) -> Unit) {
    val mine = GradeVotes.parts(picked)
    Column(Modifier.padding(top = 6.dp).alpha(if (enabled) 1f else 0.38f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GradeVotes.ALL.chunked(GradeVotes.SUFFIXES.size).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { g ->
                    val on = g in mine
                    Box(
                        Modifier.weight(1f).alpha(if (mine.isEmpty() || on) 1f else 0.45f).clip(RoundedCornerShape(12.dp)).background(gradeFill(g))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .then(if (on) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onBackground, RoundedCornerShape(12.dp)) else Modifier)
                            .selectable(selected = on, enabled = enabled, role = Role.Button) { onPick(g) }.defaultMinSize(minHeight = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            g.uppercase(), maxLines = 1, color = if (gradeArgb(g).third) Color(0xFF1C1C1A) else Color.White,
                            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp, platformStyle = NoFontPadding)
                        )
                    }
                }
            }
        }
    }
}

/** Hacia dónde mira y cuándo le da el sol: de la piedra entera o, si tiene varias fotos, de la que se elija. */
@Composable
internal fun AspectVoteSheet(photo: Int?, faces: Int, community: StoneCommunity, onPhoto: (Int?) -> Unit, onVote: (String) -> Unit, onDismiss: () -> Unit) {
    FloatingSheet(stringResource(R.string.fl_faces_to), onDismiss) {
        if (faces > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoicePill(stringResource(R.string.fl_whole_stone), photo == null, { onPhoto(null) })
            repeat(faces) { i -> ChoicePill(stringResource(R.string.fl_photo_number, i + 1), photo == i, { onPhoto(i) }) }
        }
        OrientationVoteContent(community.aspects.firstOrNull { it.photoIndex == photo }, onVote)
        community.sunOf(photo)?.takeIf { it.hours.isNotEmpty() }?.let { SunStrip(it, Modifier.padding(top = 14.dp)) }
    }
}

/** Una línea con hacia dónde mira la foto que se está viendo ([photo]; null si solo hay una) y, debajo, el sol de hoy en ella. */
@Composable
internal fun StoneAspectCard(photo: Int?, community: StoneCommunity, onVote: () -> Unit) {
    val shown = StoneAspects.shown(community.aspects, photo)
    // Si esa foto no tiene orientación propia, vale el sol de la piedra entera.
    val sun = community.sunOf(photo)?.takeIf { it.hours.isNotEmpty() } ?: community.sun.takeIf { shown?.photoIndex == null }
    Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 14.dp, vertical = 2.dp)) {
        AspectRow(photo?.takeIf { shown?.photoIndex == it }?.let { stringResource(R.string.fl_photo_number, it + 1) }, shown, onVote)
        sun?.takeIf { it.hours.isNotEmpty() }?.let { SunStrip(it, Modifier.padding(bottom = 8.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AspectRow(what: String?, summary: OrientationSummary?, onClick: () -> Unit) {
    val votes = summary?.votes?.values?.sum() ?: 0
    val aspect = summary?.consensus
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 44.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Outlined.Explore, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(
                if (aspect != null) stringResource(R.string.fl_looks_to, CatalogLabels.aspect(aspect)) else stringResource(R.string.fl_looks_unknown),
                color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            )
            val detail = listOfNotNull(what, votes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.fl_votes, it, it) }).joinToString(" · ")
            if (detail.isNotEmpty()) Text(
                detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp)
            )
        }
        Text(stringResource(R.string.fl_vote_verb), color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp))
    }
}
