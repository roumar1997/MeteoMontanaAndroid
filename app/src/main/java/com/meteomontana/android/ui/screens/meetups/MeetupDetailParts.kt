package com.meteomontana.android.ui.screens.meetups

import com.meteomontana.android.ui.meetups.MemberAvatar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.model.MeetupMember
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.ui.theme.Spacing

// Piezas de la ficha de quedada: fila de persona, avatar y diálogos de editar descripción y denunciar.

@Composable
internal fun MemberRow(member: MeetupMember, canKick: Boolean,
                      onProfileClick: () -> Unit, onKick: () -> Unit) {
    var showConfirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onProfileClick)
        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        MemberAvatar(member.photoUrl, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(member.displayName ?: member.username ?: member.uid,
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            member.username?.let {
                Text("@$it", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (canKick) {
            IconButton(onClick = { showConfirm = true }) {
                Icon(Icons.Outlined.PersonRemove, stringResource(R.string.meetup_detail_kick), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (showConfirm) {
        AlertDialog(onDismissRequest = { showConfirm = false },
            title = { Text(stringResource(R.string.meetup_detail_screen_v2_expulsar_participante)) },
            text = { Text(stringResource(R.string.meetup_detail_screen_v2_expulsar_a_1_s, member.displayName ?: member.username ?: "")) },
            confirmButton = { TextButton(onClick = { showConfirm = false; onKick() }) {
                Text(stringResource(R.string.meetup_detail_screen_v2_expulsar), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text(stringResource(R.string.common_cancel).uppercase()) } })
    }
}


@Composable
internal fun EditDescriptionDialog(initial: String, saving: Boolean,
                                  onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.meetup_detail_screen_v2_detalles_de_la_quedada)) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.meetup_detail_screen_v2_material_nivel_punto_de_encuentro)) },
            minLines = 3, maxLines = 8) },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = !saving) {
            if (saving) CircularProgressIndicator(Modifier.size(16.dp)) else Text(stringResource(com.meteomontana.android.core.ui.R.string.common_save).uppercase()) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel).uppercase()) } })
}

@Composable
internal fun ReportMeetupDialog(onDismiss: () -> Unit, onReport: (String) -> Unit) {
    val reasons = listOf("SPAM" to stringResource(R.string.report_dialog_v3_spam_o_publicidad), "INAPPROPRIATE" to "Contenido inapropiado",
        "HARASSMENT" to "Acoso", "OTHER" to stringResource(R.string.report_dialog_v3_otro_motivo))
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.meetup_detail_screen_v2_denunciar_quedada)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.meetup_detail_screen_v2_selecciona_el_motivo), style = MaterialTheme.typography.bodyMedium)
            reasons.forEach { (code, label) -> TextButton(onClick = { onReport(code) },
                modifier = Modifier.fillMaxWidth()) { Text(label, Modifier.fillMaxWidth()) } }
        } }, confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel).uppercase()) } })
}
