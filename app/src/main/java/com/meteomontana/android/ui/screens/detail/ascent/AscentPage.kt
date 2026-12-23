package com.meteomontana.android.ui.screens.detail.ascent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.HeightGroup
import com.meteomontana.android.domain.model.FeatureKey
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.GuideHost
import com.meteomontana.android.ui.screens.FullPage
import com.meteomontana.android.ui.screens.detail.GradePill
import com.meteomontana.android.ui.screens.schools.explore.HelpIcon
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.screens.schools.explore.stoneName
import com.meteomontana.android.ui.theme.Sans
import java.time.LocalDate

/** Mi altura, si hay que preguntarla y cómo guardarla. */
internal class AscentHeight(val mine: HeightGroup?, val ask: Boolean, val onSet: (HeightGroup) -> Unit)

/** Apuntar un ascenso o corregirlo: cuándo, cómo salió, qué grado le das, foto y feed. Todo cabe y «Guardar» no se mueve. */
@Composable
internal fun AscentPage(
    ascent: PendingAscent, myVote: String?, height: AscentHeight, initialShare: Boolean,
    onSave: (AscentForm) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now() }
    // Si el servidor ha puesto en pausa publicar, el interruptor no se enciende; el diario sigue igual.
    val flags = LocalFeatureFlags.current
    val canShare = flags.isEnabled(FeatureKey.FEED_PUBLISH)
    var form by remember { mutableStateOf(AscentForm.of(ascent, today, initialShare && canShare)) }
    val vote = form.vote.let { if (it != null) it.grade else myVote }
    // Un voto cuenta en el grupo de tu altura: sin saberla no se puede guardar (vale «prefiero no decirlo»).
    val needsHeight = height.ask && form.vote?.grade != null
    var removing by remember { mutableStateOf(false) }
    FullPage(
        stringResource(if (ascent.editing) R.string.fl_ascent_edit else R.string.fl_done), onDismiss, actions = { HelpIcon("ascent") },
        footer = {
            FloatingTextButton(stringResource(if (form.share) R.string.fl_ascent_save_share else R.string.fl_ascent_save), Modifier.fillMaxWidth(), enabled = !needsHeight) { onSave(form) }
        }
    ) {
        GuideHost("ascent", Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AscentLine(ascent)
                Column(Modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    WhenSection(form.date, today) { form = form.copy(date = it) }
                    HowSection(form.style) { form = form.copy(style = it) }
                    GradeSection(ascent.line.grade, vote) { form = form.copy(vote = AscentForm.Vote(nextAscentVote(it, vote))) }
                }
                if (height.ask) HeightCard(height, needsHeight)
                AscentFeedCard(form, canShare, flags.messageFor(FeatureKey.FEED_PUBLISH)) { form = it }
                if (ascent.editing) Text(
                    stringResource(R.string.fl_ascent_remove), Modifier.clip(CircleShape).clickable(role = Role.Button) { removing = true }.padding(horizontal = 18.dp, vertical = 14.dp),
                    color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                )
            }
        }
    }
    if (removing) UnmarkDialog(onConfirm = { removing = false; onRemove() }) { removing = false }
}

/** Qué línea es: su recorte, su nombre, dónde está y su grado. */
@Composable
private fun AscentLine(ascent: PendingAscent) {
    val line = ascent.line
    val photo = remember(ascent.block, line.id) { ascent.block.facesOrDerived().firstOrNull { f -> f.lines.any { it.id == line.id } }?.photoPath }
    Row(Modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LineThumb(photo, line.linePath, line.grade, side = 56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(line.name.ifBlank { stringResource(R.string.fl_unnamed) }, color = MaterialTheme.colorScheme.onBackground, style = rowTitle(17))
            Text("${ascent.schoolName} · ${stoneName(ascent.block.name)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
        }
        line.grade?.takeIf { it.isNotBlank() }?.let { GradePill(it) }
    }
}

/** Solo sale si nunca la has dicho. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeightCard(height: AscentHeight, needed: Boolean) {
    Column(Modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AscentTitle(stringResource(R.string.fl_your_height), optional = !needed)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(HeightGroup.TALL to R.string.fl_height_tall, HeightGroup.SHORT to R.string.fl_height_short, HeightGroup.UNSPECIFIED to R.string.fl_height_none).forEach { (group, label) ->
                ChoicePill(stringResource(label), height.mine == group, { height.onSet(group) })
            }
        }
        SheetNote(stringResource(if (needed) R.string.fl_height_needed else R.string.fl_height_why))
    }
}

/** Quitar un «Hecho» borra esa entrada del diario: se pregunta. */
@Composable
internal fun UnmarkDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(stringResource(R.string.sguide_unmark_title)) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.sguide_unmark), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
)
