package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.StepperButton
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.ui.theme.terraFillColor

// Piezas de «Nueva quedada» que se repiten en sus tres pasos.

/** Tres segmentos; los [step] primeros en terracota. */
@Composable
internal fun WizardProgress(step: Int) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    (1..3).forEach { i ->
        Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(if (i <= step) terraFillColor() else MaterialTheme.colorScheme.outline))
    }
}

/** La pregunta grande de cada paso. */
@Composable
internal fun WizardQuestion(text: String) = Text(
    text.replace('\n', ' '), Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif,
    fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp
)

/** Un sitio de la lista: icono, nombre y dónde está. */
@Composable
internal fun PlaceRow(name: String, detail: String?, gym: Boolean, trailing: ImageVector?, onClick: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).defaultMinSize(minHeight = 52.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    MeetupPlaceIcon(gym, score = null, size = 40.dp)
    Column(Modifier.weight(1f)) {
        Text(name, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp)
    }
    if (trailing != null) Icon(trailing, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
}

/** Los próximos días, varios a la vez; el elegido enseña la nota que se espera. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeetupDayPicker(selected: Set<String>, scores: Map<String, Int>, onToggle: (String) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
) {
    nextDays(DAYS_AHEAD).forEach { day ->
        val on = day in selected
        Row(
            Modifier.clip(CircleShape).background(if (on) terraFillColor() else MaterialTheme.colorScheme.surface)
                .toggleable(on, role = Role.Checkbox) { onToggle(day) }.defaultMinSize(minHeight = 36.dp).padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                formatWeekday(day), color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans,
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp
            )
            if (on) scores[day]?.let { score ->
                Text(
                    "$score", Modifier.clip(CircleShape).background(Color.White).padding(horizontal = 7.dp, vertical = 1.dp), color = scoreColor(score),
                    fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp
                )
            }
        }
    }
}

/** «texto   − 2 +». Con [onMinus] o [onPlus] nulos el botón se apaga. */
@Composable
internal fun StepperRow(label: String, value: Int, onMinus: (() -> Unit)?, onPlus: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically
) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    StepperButton("−", onMinus, primary = false, description = "$label −", size = 38)
    Text(
        "$value", Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold,
        fontSize = 20.sp
    )
    StepperButton("+", onPlus, primary = true, description = "$label +", size = 38)
}
