package com.meteomontana.android.ui.screens.gyms

import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.screens.profile.MenuRow
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.screens.propose.FieldLabel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymReportIssue
import com.meteomontana.android.domain.model.gym.GymScalePresets
import com.meteomontana.android.ui.theme.terraFillColor

/** Mejorar la ficha: mandar una foto o corregir un dato. Las dos cosas las revisa un admin antes de verse. */
@Composable
internal fun GymImproveCard(gym: Gym, viewModel: GymReportViewModel = hiltViewModel(key = "gym_photo"), onFix: () -> Unit) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val pick = rememberGymPhotoPicker { uri -> viewModel.sendCorrection(gym.id, setOf(GymReportIssue.OTHER), PHOTO_COMMENT, uri) }
    val note = when (status) {
        ReportStatus.SENT -> R.string.gym_sent
        ReportStatus.FAILED -> R.string.gym_send_error
        ReportStatus.SENDING -> R.string.pr_sending
        else -> R.string.gym_photo_own_only
    }
    MenuCard {
        MenuRow(CumbreIcons.Camera, stringResource(R.string.gym_photo_add), { if (status != ReportStatus.SENDING) pick() }, detail = stringResource(note))
        MenuLine()
        MenuRow(CumbreIcons.Pencil, stringResource(R.string.gym_fix_cta), onFix)
    }
}

private const val PHOTO_COMMENT = "Foto de la comunidad"

/** Editor de «Escala de colores o grados»: Colores | Grados y, con colores, tocarlos de fácil a difícil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GymScaleEditor(
    grades: Boolean,
    onGrades: (Boolean) -> Unit,
    picked: List<String>,
    onPicked: (List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.gym_scale_title))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoicePill(stringResource(R.string.gym_scale_colors), !grades, { onGrades(false) })
            ChoicePill(stringResource(R.string.gym_scale_grades), grades, { onGrades(true) })
        }
        if (!grades) {
            Text(stringResource(R.string.gym_scale_pick), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GymScalePresets.colors.forEach { lv ->
                    val order = picked.indexOf(lv.name) + 1
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(parseHex(lv.hex))
                            .border(if (order > 0) 3.dp else 1.dp, if (order > 0) terraFillColor() else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { onPicked(if (order > 0) picked - lv.name else picked + lv.name) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (order > 0) Text(
                            order.toString(), fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            color = if (lv.name == "blanco" || lv.name == "amarillo") Color.Black else Color.White
                        )
                    }
                }
            }
            if (picked.size < GymScalePresets.MIN_LEVELS) Text(stringResource(R.string.gym_scale_need), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
