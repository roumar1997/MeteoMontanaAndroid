package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.gym.GymListItem
import com.meteomontana.android.domain.model.gym.GymOpenStatus
import com.meteomontana.android.ui.components.PinCard
import com.meteomontana.android.ui.components.PinCardAction
import com.meteomontana.android.ui.components.PinCardIcon
import com.meteomontana.android.ui.components.PinCardText
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.components.gymGlyph
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.rainBlue
import com.meteomontana.android.ui.screens.gyms.GymPresentation
import com.meteomontana.android.ui.theme.gymTone
import com.meteomontana.android.util.CatalogLabels

/** Qué hace la tarjeta del punto tocado. */
class PinActions(val close: () -> Unit, val fix: () -> Unit)

/** La escuela tocada en el mapa: su nota, la roca, a cuánto está y si está seca. [lines] = cuántas líneas ha encontrado la búsqueda. */
@Composable
internal fun SchoolPinCard(school: School, score: Int?, dry: Boolean?, distanceKm: Double?, lines: String?, onOpen: (String) -> Unit, pin: PinActions) = PinCard(
    PinCardText(
        school.name,
        listOfNotNull(school.rockType?.takeIf { it.isNotBlank() }?.let { CatalogLabels.rock(it) }, distanceKm?.let { "${it.toInt()} km" }, lines).joinToString(" · "),
        dry?.let { stringResource(if (it) R.string.schools_card_dry_rock else R.string.schools_card_wet_rock) to if (it) okColor() else rainBlue() }
    ),
    school.lat to school.lon, PinCardAction(stringResource(R.string.tc_open_school)) { onOpen(school.id) }, pin.close,
    PinCardAction(stringResource(R.string.tc_fix), pin.fix)
) { ScoreRing(score, wet = dry == false, diameter = androidx.compose.ui.unit.Dp(48f)) }

/** El rocódromo tocado en el mapa: dónde está, a cuánto y si está abierto. */
@Composable
internal fun GymPinCard(item: GymListItem, status: GymOpenStatus, onOpen: (Long) -> Unit, pin: PinActions) = item.gym.let { gym ->
    val open = status is GymOpenStatus.Open || status == GymOpenStatus.AlwaysOpen
    PinCard(
        PinCardText(
            gym.name, listOfNotNull(gym.city.takeIf { it.isNotBlank() }, GymPresentation.distanceText(item.distanceKm)).joinToString(" · "),
            GymPresentation.openStatusText(status)?.let { it to if (open) okColor() else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant }
        ),
        gym.lat to gym.lon, PinCardAction(stringResource(R.string.tc_open_gym)) { onOpen(gym.id) }, pin.close,
        PinCardAction(stringResource(R.string.tc_fix), pin.fix)
    ) { PinCardIcon(gymGlyph(gym.kind), gymTone(gym.kind).text) }
}
