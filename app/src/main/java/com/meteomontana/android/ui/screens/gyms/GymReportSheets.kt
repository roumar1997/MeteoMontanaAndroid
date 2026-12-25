package com.meteomontana.android.ui.screens.gyms

import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.meteomontana.android.ui.components.MiniSatellite
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.screens.propose.FieldLabel
import com.meteomontana.android.ui.theme.Sans
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymKind
import com.meteomontana.android.domain.model.gym.GymReportIssue
import kotlinx.coroutines.delay

private val issueLabels = mapOf(
    GymReportIssue.IS_FREE to R.string.gym_issue_free,
    GymReportIssue.IS_PAID to R.string.gym_issue_paid,
    GymReportIssue.CLOSED to R.string.gym_issue_closed,
    GymReportIssue.IS_BOULDER to R.string.gym_issue_boulder,
    GymReportIssue.IS_ROPE to R.string.gym_issue_rope,
    GymReportIssue.SCALE to R.string.gym_issue_scale,
    GymReportIssue.WRONG_LOCATION to R.string.gym_issue_location,
    GymReportIssue.OTHER to R.string.gym_issue_other
)

/**
 * «Corregir datos» (maqueta): chips de lo que falla, comentario, foto opcional y «Enviar». Lo recibe un admin.
 */
@Composable
fun GymReportSheet(gym: Gym, onDismiss: () -> Unit, viewModel: GymReportViewModel = hiltViewModel()) {
    var issues by rememberSaveable { mutableStateOf(setOf<String>()) }
    var comment by rememberSaveable { mutableStateOf("") }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var scaleGrades by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    val status by viewModel.status.collectAsStateWithLifecycle()
    val pickPhoto = rememberGymPhotoPicker { photoUri = it }
    CloseWhenSent(status) { viewModel.reset(); onDismiss() }
    val wantsScale = GymReportIssue.SCALE.code in issues
    val proposal = com.meteomontana.android.domain.model.gym.GymScalePresets.proposal(
        if (scaleGrades) com.meteomontana.android.domain.model.gym.GymScaleType.GRADES else com.meteomontana.android.domain.model.gym.GymScaleType.COLORS, picked
    )

    FloatingSheet(
        stringResource(R.string.gym_fix_title), onDismiss = { viewModel.reset(); onDismiss() }, subtitle = gym.name,
        footer = {
            SendBlock(status, enabled = (issues.isNotEmpty() || comment.isNotBlank()) && (!wantsScale || proposal != null)) {
                viewModel.sendCorrection(
                    gym.id, issues.mapNotNull { GymReportIssue.fromCode(it) }.toSet(), comment, photoUri, scale = if (wantsScale) proposal else null
                )
            }
        }
    ) {
        FieldLabel(stringResource(R.string.gym_fix_what))
        Pills {
            issueLabels.forEach { (issue, label) ->
                ChoicePill(stringResource(label), issue.code in issues, { issues = if (issue.code in issues) issues - issue.code else issues + issue.code })
            }
        }
        if (wantsScale) GymScaleEditor(scaleGrades, { scaleGrades = it }, picked, { picked = it })
        FieldLabel(stringResource(R.string.gym_comment))
        SheetField(comment, { comment = it }, stringResource(R.string.gym_comment_hint), maxLines = 6)
        PhotoRow(photoUri, pickPhoto)
    }
}

/** «Añadir un muro que falta»: nombre, tipo, modalidad y el punto del mapa. Se publica tras revisión. */
@Composable
fun NewGymSheet(lat: Double, lon: Double, onDismiss: () -> Unit, viewModel: GymReportViewModel = hiltViewModel()) {
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(GymKind.FREE) }
    var boulder by rememberSaveable { mutableStateOf(false) }
    var rope by rememberSaveable { mutableStateOf(false) }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    val status by viewModel.status.collectAsStateWithLifecycle()
    val pickPhoto = rememberGymPhotoPicker { photoUri = it }
    LaunchedEffect(Unit) { viewModel.reset() }
    CloseWhenSent(status) { viewModel.reset(); onDismiss() }

    FloatingSheet(
        stringResource(R.string.gym_new_title), onDismiss = { viewModel.reset(); onDismiss() },
        footer = { SendBlock(status, enabled = name.isNotBlank()) { viewModel.sendNewGym(name, lat, lon, kind, boulder, rope, photoUri) } }
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniSatellite(lat, lon, side = 60.dp, zoom = 17)
            SheetNote(stringResource(R.string.gym_new_place_note))
        }
        FieldLabel(stringResource(R.string.gym_new_name))
        SheetField(name, { name = it }, stringResource(R.string.gym_new_name_hint), properName = true)
        FieldLabel(stringResource(R.string.sb_gym_kind))
        Pills {
            ChoicePill(stringResource(R.string.gym_new_kind_free), kind == GymKind.FREE, { kind = GymKind.FREE })
            ChoicePill(stringResource(R.string.gym_new_kind_municipal), kind == GymKind.MUNICIPAL, { kind = GymKind.MUNICIPAL })
            ChoicePill(stringResource(R.string.gym_new_kind_commercial), kind == GymKind.COMMERCIAL, { kind = GymKind.COMMERCIAL })
        }
        FieldLabel(stringResource(R.string.sb_gym_climb))
        Pills {
            ChoicePill(stringResource(R.string.gym_disc_boulder), boulder, { boulder = !boulder })
            ChoicePill(stringResource(R.string.gym_disc_rope), rope, { rope = !rope })
        }
        PhotoRow(photoUri, pickPhoto)
    }
}

/** Enviado: se enseña la confirmación un momento y la hoja se cierra sola. */
@Composable
private fun CloseWhenSent(status: ReportStatus, onDismiss: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(status) { if (status == ReportStatus.SENT) { delay(1500); dismiss() } }
}

/** La foto elegida, a la vista, para no mandar otra sin querer. */
@Composable
private fun PhotoRow(photoUri: String?, onPick: () -> Unit) = Row(
    Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    if (photoUri != null) AsyncImage(photoUri, null, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
    ChoicePill(stringResource(if (photoUri == null) R.string.gym_add_photo else R.string.gym_change_photo), false, onPick)
    if (photoUri == null) Text(stringResource(R.string.gym_optional), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp)
}

/** «Enviar», quién lo mira y cómo ha ido. */
@Composable
private fun SendBlock(status: ReportStatus, enabled: Boolean, onSend: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val sending = status == ReportStatus.SENDING
    WideButton(
        stringResource(if (sending) R.string.pr_sending else R.string.gym_send), onSend, Modifier.fillMaxWidth(), enabled = enabled && !sending && status != ReportStatus.SENT
    )
    val note = when (status) {
        ReportStatus.SENT -> R.string.gym_sent
        ReportStatus.FAILED -> R.string.gym_send_error
        else -> R.string.gym_review_note
    }
    Text(
        stringResource(note), Modifier.padding(top = 6.dp), textAlign = TextAlign.Center, fontFamily = Sans, fontSize = 13.sp,
        color = if (status == ReportStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Selector de foto del sistema (DOCUMENTOS, no el selector de fotos): conserva el EXIF y no necesita el permiso
 * READ_MEDIA_IMAGES, que Play prohíbe. Devuelve el URI como texto para el VM.
 */
@Composable
internal fun rememberGymPhotoPicker(onPick: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onPick(it.toString()) }
    }
    return { launcher.launch(arrayOf("image/*")) }
}
