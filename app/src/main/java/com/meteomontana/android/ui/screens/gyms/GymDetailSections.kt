package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymKind
import com.meteomontana.android.domain.model.gym.GymScale
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.gymTone
import com.meteomontana.android.util.CatalogLabels

/** Escala de la sala, horario, precio orientativo con su fecha y servicios. */
@Composable
internal fun GymInfoSections(gym: Gym) {
    GymScaleCard(gym.scale)
    PageCard(stringResource(R.string.gp_hours)) { InfoLines(GymPresentation.hoursLines(gym.openingHours), R.string.gym_hours_unknown) }
    val price = GymPresentation.priceInfo(gym)
    PageCard(stringResource(R.string.gp_price)) {
        InfoLines(price.lines, R.string.gym_price_unknown)
        price.note?.let { SheetNote(it) }
    }
    PageCard(stringResource(R.string.gp_services)) {
        Column {
            ServiceRow(R.drawable.ic_autobelay, R.string.gym_service_autobelay, gym.hasAutobelay)
            MenuLine()
            ServiceRow(R.drawable.ic_gear_rental, R.string.gym_service_gear, gym.hasGearRental)
            MenuLine()
            ServiceRow(R.drawable.ic_kids, R.string.gym_service_kids, gym.kidsFriendly)
            MenuLine()
            ServiceRow(R.drawable.ic_beginner, R.string.gym_service_beginner, gym.beginnerFriendly)
        }
    }
}

@Composable
private fun InfoLines(lines: List<String>, unknown: Int) =
    if (lines.isEmpty()) SheetNote(stringResource(unknown))
    else lines.forEach { Text(it, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 20.sp)) }

/** Cómo se mide aquí: los colores de la sala, de fácil a difícil, con su rango de grado si se conoce; o por grado. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GymScaleCard(scale: GymScale?) = PageCard(stringResource(R.string.gp_scale)) {
    if (scale == null || !scale.isColors) SheetNote(stringResource(if (scale == null) R.string.gym_unknown else R.string.gym_train_by_grade))
    else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            scale.levels.forEach { level ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(parseHex(level.hex)).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    Text(
                        GymPresentation.gradeRange(level.gradeFrom, level.gradeTo) ?: CatalogLabels.holdColor(level.name),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 12.sp
                    )
                }
            }
        }
        SheetNote(stringResource(R.string.gym_scale_easy_hard))
    }
}

/** Un servicio: lo hay, no lo hay o no se sabe. */
@Composable
private fun ServiceRow(icon: Int, label: Int, value: Boolean?) = Row(
    Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (value == true) MaterialTheme.colorScheme.primary else muted)
    Text(stringResource(label), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontSize = 15.sp)
    Text(
        GymPresentation.serviceValue(value), color = if (value == true) gymTone(GymKind.FREE).text else muted,
        fontFamily = Sans, fontWeight = if (value == null) FontWeight.Normal else FontWeight.SemiBold, fontSize = 14.sp
    )
}

/** Lo último de la ficha: si alguien la ha confirmado y el crédito de OpenStreetMap (ODbL). */
@Composable
internal fun GymFooterNotes(gym: Gym) = Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val style = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
    Text(GymPresentation.verificationText(gym.verification), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
    Text(stringResource(R.string.gym_osm_credit), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
}
