package com.meteomontana.android.ui.screens.submissions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.data.outbox.QueueFailure
import com.meteomontana.android.data.outbox.QueuedContribution
import com.meteomontana.android.domain.usecase.contributions.ProposalType
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.PageLabel
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor
import java.io.File

/** «A medias» y «Esperando conexión»: lo que está en este móvil y todavía no ha llegado a nadie. */
@Composable
internal fun UnsentSections(halfDone: List<HalfDone>, waiting: List<QueuedContribution>, viewModel: UnsentViewModel, onContinue: (schoolId: String, HalfDone) -> Unit) {
    var discarding by remember { mutableStateOf<HalfDone?>(null) }
    var deleting by remember { mutableStateOf<QueuedContribution?>(null) }
    var lost by remember { mutableStateOf(false) }
    if (halfDone.isNotEmpty()) PageLabel(stringResource(R.string.pp_half), Modifier.padding(start = 4.dp))
    halfDone.forEach { d -> HalfDoneRow(d, onDiscard = { discarding = d }) { d.schoolId?.let { onContinue(it, d) } ?: run { lost = true } } }
    if (waiting.isNotEmpty()) PageLabel(stringResource(R.string.pp_waiting), Modifier.padding(start = 4.dp))
    waiting.forEach { q -> WaitingRow(q, onRetry = { viewModel.retry(q) }, onDelete = { deleting = q }) }

    discarding?.let { d ->
        ConfirmSheet(stringResource(R.string.pp_discard_title), stringResource(R.string.pp_discard_note), stringResource(R.string.pr_discard), { viewModel.discard(d) }) { discarding = null }
    }
    deleting?.let { q ->
        ConfirmSheet(stringResource(R.string.pp_delete_title), stringResource(R.string.pp_delete_note), stringResource(R.string.pp_delete), { viewModel.delete(q) }) { deleting = null }
    }
    if (lost) FloatingSheet(stringResource(R.string.pp_half), { lost = false }) { SheetNote(stringResource(R.string.pp_no_school)) }
}

@Composable
private fun HalfDoneRow(draft: HalfDone, onDiscard: () -> Unit, onOpen: () -> Unit) = ProposalCardRow(draft.photo, CumbreIcons.Pencil, onOpen, trailing = {
    IconButton(onDiscard) { Icon(CumbreIcons.Close, stringResource(R.string.pr_discard), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}) {
    RowTitle(if (draft.ref.edit) changesIn(draft.stone) else stringResource(R.string.my_submissions_screen_v3_piedra_nueva))
    val photos = draft.photos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.pp_photos, it, it) }
    listOfNotNull(draft.firstLine?.let { "«$it»" }, photos).takeIf { it.isNotEmpty() }?.let { RowNote(it.joinToString(" · ")) }
    draft.schoolName?.let { RowNote(it) }
    RowNote(stringResource(R.string.pp_saved_at, relativeTime(draft.savedAt)))
}

@Composable
private fun WaitingRow(row: QueuedContribution, onRetry: () -> Unit, onDelete: () -> Unit) {
    // Las del servidor van tal cual; las de este móvil son una ruta.
    val photo = row.photo?.let { if (it.startsWith("http")) it else File(it) }
    ProposalCardRow(photo, typeIcon(row.type), onOpen = null) {
        RowTitle(if (row.type == ProposalType.Lines) changesIn(row.name) else stringResource(row.type.label))
        listOfNotNull(row.name?.takeIf { row.type != ProposalType.Lines }?.let { stoneName(it) }, row.schoolName).takeIf { it.isNotEmpty() }?.let { RowNote(it.joinToString(" · ")) }
        val failure = row.failure
        if (failure == null) RowNote(stringResource(R.string.pp_waiting_note))
        else Text(
            stringResource(
                when (failure) {
                    QueueFailure.PHOTO_LOST -> R.string.pp_failed_photo
                    QueueFailure.UNREADABLE -> R.string.pp_failed_unreadable
                    else -> R.string.pp_failed_rejected
                }
            ), color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp)
        )
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (failure != null) ChoicePill(stringResource(R.string.sb_retry), selected = false, onClick = onRetry)
            ChoicePill(stringResource(R.string.pp_delete), selected = false, onClick = onDelete)
        }
    }
}

/** Una fila de «Mis propuestas»: la foto o, si no tiene, qué es. */
@Composable
internal fun ProposalCardRow(photo: Any?, icon: ImageVector, onOpen: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().floatingCard().then(if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen)).padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(softTerraColor()), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(23.dp), tint = onSoftTerraColor())
        photo?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
    if (trailing != null) trailing()
    else if (onOpen != null) Icon(CumbreIcons.ChevronRight, null, Modifier.align(Alignment.CenterVertically).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun RowTitle(text: String) = Text(
    text, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, lineHeight = 19.sp)
)

@Composable
internal fun RowNote(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))

/** «Cambios en Piedra 12», o sin decir cuál si no se sabe. */
@Composable
internal fun changesIn(stone: String?): String =
    if (stone.isNullOrBlank()) stringResource(R.string.sb_type_lines) else stringResource(R.string.pp_changes_in, stoneName(stone))
