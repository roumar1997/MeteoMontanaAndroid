package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.Signpost
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.MiniSatellite
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.screens.PageLabel
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.screens.schools.OptionCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.Sans
import java.util.Locale

/** Las opciones de «Proponer». [onResume] solo si quedó una piedra a medias en este móvil. */
internal class ProposeChoices(
    val onAdd: (PlaceKind) -> Unit, val onFromPhoto: () -> Unit, val onResume: (() -> Unit)?,
    val onPosition: () -> Unit, val onName: () -> Unit, val onStyle: () -> Unit
)

/** Qué se quiere proponer: arriba lo que se añade; abajo, lo que está mal. */
@Composable
internal fun ProposeChooseSheet(choices: ProposeChoices, onDismiss: () -> Unit) {
    FloatingSheet(stringResource(R.string.pr_title), onDismiss, subtitle = stringResource(R.string.pr_subtitle)) {
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.onResume?.let { OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_resume), stringResource(R.string.pr_resume_note), onClick = it) }
            PageLabel(stringResource(R.string.pr_group_add), Modifier.padding(start = 4.dp, top = 4.dp))
            OptionCard(CumbreIcons.Camera, stringResource(R.string.pr_from_photo), stringResource(R.string.pr_from_photo_note), onClick = choices.onFromPhoto)
            OptionCard(CumbreIcons.Mountain, stringResource(R.string.pr_stone), stringResource(R.string.pr_stone_note)) { choices.onAdd(PlaceKind.STONE) }
            OptionCard(Icons.Outlined.LocalParking, stringResource(R.string.pr_parking), stringResource(R.string.pr_parking_note)) { choices.onAdd(PlaceKind.PARKING) }
            OptionCard(Icons.Outlined.Signpost, stringResource(R.string.pr_sector), stringResource(R.string.pr_sector_note)) { choices.onAdd(PlaceKind.SECTOR) }
            PageLabel(stringResource(R.string.pr_group_fix), Modifier.padding(start = 4.dp, top = 8.dp))
            OptionCard(CumbreIcons.Pin, stringResource(R.string.pr_fix_position), stringResource(R.string.pr_fix_position_note), onClick = choices.onPosition)
            OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_fix_name), stringResource(R.string.pr_fix_name_note), onClick = choices.onName)
            OptionCard(CumbreIcons.Sliders, stringResource(R.string.pr_fix_style), stringResource(R.string.pr_fix_style_note), onClick = choices.onStyle)
        }
    }
}

/** Nombre y notas de un parking o de un sector, con el sitio a la vista. */
@Composable
internal fun PlaceDetailsSheet(state: ProposalState, step: ProposeStep.PlaceDetails, sending: Sending, onSend: () -> Unit, onSaveOffline: () -> Unit) {
    val parking = step.kind == PlaceKind.PARKING
    FloatingSheet(
        stringResource(if (parking) R.string.pr_new_parking else R.string.pr_new_sector), onDismiss = state::changePlace,
        subtitle = if (parking) null else stringResource(R.string.pr_sector_hint),
        footer = { SendFooter(sending, enabled = parking || state.placeName.isNotBlank(), onSend = onSend, onSaveOffline = onSaveOffline) }
    ) {
        PlaceRow(step.lat, step.lon, state::changePlace)
        FieldLabel(stringResource(if (parking) R.string.pr_name_optional else R.string.pr_name))
        SheetField(state.placeName, { state.placeName = it }, stringResource(if (parking) R.string.pr_parking_example else R.string.pr_sector_example))
        FieldLabel(stringResource(R.string.pr_notes))
        SheetField(
            state.placeNotes, { state.placeNotes = it }, stringResource(if (parking) R.string.pr_parking_notes_example else R.string.pr_sector_notes_example), maxLines = 5
        )
    }
}

/** El sitio elegido, en pequeño, con sus coordenadas y cómo cambiarlo. */
@Composable
internal fun PlaceRow(lat: Double, lon: Double, onChange: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MiniSatellite(lat, lon, side = 60.dp, zoom = 17)
        Text(
            "%.5f\n%.5f".format(Locale.US, lat, lon), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = Mono, fontSize = 12.5.sp, lineHeight = 18.sp)
        )
        ChoicePill(stringResource(R.string.pr_change_place), selected = false, onClick = onChange)
    }
}

@Composable
internal fun FieldLabel(text: String) = PageLabel(text, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp))

/** Lo que pone hoy y, debajo, lo que se propone. */
@Composable
private fun NowAndProposed(now: String, proposed: @Composable () -> Unit) {
    FieldLabel(stringResource(R.string.pr_now))
    Text(now, Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp))
    FieldLabel(stringResource(R.string.pr_proposed))
    proposed()
    Spacer(Modifier.height(6.dp))
}

@Composable
internal fun SchoolNameSheet(current: String, sending: Sending, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(current) }
    val changed = name.isNotBlank() && name.trim() != current.trim()
    FloatingSheet(stringResource(R.string.pr_fix_name), onDismiss, footer = { SendFooter(sending, changed, { onSend(name) }) }) {
        NowAndProposed(current) { SheetField(name, { name = it }, stringResource(R.string.pr_name)) }
    }
}

/** Sale marcado lo que la escuela ya tiene, para no borrar sin querer un estilo que estaba bien. */
@Composable
internal fun SchoolStyleSheet(current: String?, sending: Sending, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val before = remember(current) { current.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet() }
    var chosen by remember(before) { mutableStateOf(before) }
    val nothing = stringResource(R.string.pr_unknown)
    FloatingSheet(stringResource(R.string.pr_fix_style), onDismiss, footer = {
        SendFooter(sending, chosen.isNotEmpty() && chosen != before, { onSend(chosen.sorted().joinToString(",")) })
    }) {
        SheetNote(stringResource(R.string.pr_style_note))
        NowAndProposed(before.sorted().map { styleLabel(it) }.joinToString(" · ").ifEmpty { nothing }) {
            // Lo que se manda es siempre el valor del catálogo, no el texto en el idioma del móvil.
            Pills { (before + CATALOG_STYLES).sorted().forEach { s -> ChoicePill(styleLabel(s), s in chosen, { chosen = if (s in chosen) chosen - s else chosen + s }) } }
        }
    }
}

internal val CATALOG_STYLES = setOf("Bloque", "Vía")

@Composable
internal fun styleLabel(style: String): String = when (style) {
    "Bloque" -> stringResource(R.string.pr_style_boulder)
    "Vía" -> stringResource(R.string.pr_style_route)
    else -> style
}

/** Enviada, publicada (personas de confianza) o guardada hasta que haya cobertura. */
@Composable
internal fun SentSheet(queued: Boolean, trusted: Boolean, onClose: () -> Unit, onMyProposals: () -> Unit) {
    val (title, text) = when {
        queued -> R.string.pr_queued to R.string.pr_queued_note
        trusted -> R.string.pr_published to R.string.pr_published_note
        else -> R.string.pr_sent to R.string.pr_sent_note
    }
    FloatingSheet(stringResource(title), onClose, footer = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(stringResource(R.string.pr_my_proposals), onMyProposals, Modifier.weight(1.3f), WideButtonLook.Soft)
            WideButton(stringResource(R.string.pr_ok), onClose, Modifier.weight(1f))
        }
    }) { SheetNote(stringResource(text)) }
}
