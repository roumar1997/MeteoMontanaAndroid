package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.domain.util.isStone
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.theme.softTerraColor
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.domain.util.StonePlace
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.usecase.contributions.ProposalTextLimits
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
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
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.screens.detail.StoneDraftStore
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.Sans
import java.util.Locale

/** Las opciones de «Proponer». [drafts] = las piedras de esta escuela que se dejaron a medias en este móvil. */
internal class ProposeChoices(
    val onAdd: (PlaceKind) -> Unit, val drafts: List<StoneDraftStore.Draft>, val onResume: (StoneDraftStore.Draft) -> Unit, val onCorrect: () -> Unit,
    /** Lo enviado y lo que se dejó a medias. */
    val onMine: () -> Unit
)

/** Qué se quiere proponer: añadir una de tres cosas o corregir lo que esté mal, que se elige después en el mapa. */
@Composable
internal fun ProposeChooseSheet(choices: ProposeChoices, onDismiss: () -> Unit) {
    FloatingSheet(stringResource(R.string.pr_title), onDismiss, subtitle = stringResource(R.string.pr_subtitle)) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.drafts.forEach { d -> OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_resume), draftFacts(d)) { choices.onResume(d) } }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(CumbreIcons.Mountain, stringResource(R.string.pr_stone)) { choices.onAdd(PlaceKind.STONE) }
                Tile(Icons.Outlined.LocalParking, stringResource(R.string.pr_parking)) { choices.onAdd(PlaceKind.PARKING) }
                Tile(Icons.Outlined.Signpost, stringResource(R.string.pr_sector)) { choices.onAdd(PlaceKind.SECTOR) }
            }
            OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_correct), stringResource(R.string.pr_correct_note), onClick = choices.onCorrect)
            OptionCard(CumbreIcons.List, stringResource(R.string.sb_my_proposals), stringResource(R.string.pp_mine_note), onClick = choices.onMine)
        }
    }
}

/** Con qué se la reconoce entre varias: su primera línea con nombre, las fotos que tiene y cuándo se guardó. */
@Composable
internal fun draftFacts(draft: StoneDraftStore.Draft): String {
    val name = draft.faces.flatMap { it.bloques }.firstOrNull { it.name.isNotBlank() }?.name?.trim()
    val photos = draft.faces.count { it.photoUri != null }
    return listOfNotNull(
        name?.let { "«$it»" }, photos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.pp_photos, it, it) },
        stringResource(R.string.pp_saved_at, relativeTime(draft.savedAt))
    ).joinToString(" · ")
}

@Composable
private fun RowScope.Tile(icon: ImageVector, label: String, onClick: () -> Unit) = Column(
    Modifier.weight(1f).fillMaxHeight().clip(Floating.CardShape).background(floatingCardColor()).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(softTerraColor()), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = onSoftTerraColor()) }
    Text(
        label, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 18.sp)
    )
}

/** La foto, lo primero: coloca la piedra y encima se dibujan sus líneas. También se puede sin ella. */
@Composable
internal fun StonePhotoSheet(onCamera: () -> Unit, onGallery: () -> Unit, onWithout: (() -> Unit)?, onDismiss: () -> Unit) =
    FloatingSheet(stringResource(if (onWithout == null) R.string.pr_add_photo else R.string.pr_photo_first), onDismiss, subtitle = stringResource(R.string.pr_photo_first_note)) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionCard(CumbreIcons.Camera, stringResource(R.string.photo_source_camera), onClick = onCamera)
            OptionCard(CumbreIcons.Photos, stringResource(R.string.photo_source_gallery), onClick = onGallery)
            onWithout?.let { WideButton(stringResource(R.string.pr_without_photo), it, Modifier.fillMaxWidth(), WideButtonLook.Soft) }
        }
    }

/** Las fotos elegidas: se ponen todas y luego se va foto a foto. Con una, es solo decir «empezar». [inUse] = ya tienen líneas: no se quitan desde aquí. */
@Composable
internal fun StonePhotosSheet(photos: List<Uri>, inUse: Set<Uri>, onRemove: (Int) -> Unit, onAnother: () -> Unit, onStart: () -> Unit, onDismiss: () -> Unit) = FloatingSheet(
    stringResource(R.string.pr_photos_ready), onDismiss, subtitle = stringResource(R.string.pr_photos_ready_note),
    footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(stringResource(R.string.pr_start_lines), onStart, Modifier.fillMaxWidth())
            WideButton(stringResource(R.string.pr_add_photo), onAnother, Modifier.fillMaxWidth(), WideButtonLook.Soft, icon = CumbreIcons.Plus)
        }
    }
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        photos.forEachIndexed { i, photo ->
            Box(Modifier.size(104.dp)) {
                AsyncImage(photo, stringResource(R.string.fl_photo_number, i + 1), Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                if (photo !in inUse) Box(
                    Modifier.align(Alignment.TopEnd).size(44.dp).clickable(onClickLabel = stringResource(R.string.pr_photo_remove), role = Role.Button) { onRemove(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        CumbreIcons.Close, stringResource(R.string.pr_photo_remove), Modifier.size(26.dp).background(Color.Black.copy(alpha = 0.62f), CircleShape).padding(5.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

/** Ya hay piedras ahí mismo. Solo pregunta: se puede seguir igual. */
@Composable
internal fun SameStoneSheet(step: ProposeStep.Same, onThis: (Block) -> Unit, onAnother: () -> Unit, onDismiss: () -> Unit) = FloatingSheet(
    stringResource(R.string.pr_same), onDismiss, subtitle = stringResource(R.string.pr_same_note),
    footer = { WideButton(stringResource(R.string.pr_same_no), onAnother, Modifier.fillMaxWidth()) }
) {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        step.stones.forEach { s ->
            val lines = pluralStringResource(R.plurals.pr_lines_count, s.lines.size, s.lines.size)
            OptionCard(CumbreIcons.Mountain, stoneName(s.name), stringResource(R.string.pr_same_at, StonePlace.meters(step.lat, step.lon, s.lat, s.lon), lines)) { onThis(s) }
        }
    }
}

/** Qué le pasa a lo que se ha tocado. Una piedra se llama por su número, así que lo que se corrige son sus líneas. */
@Composable
internal fun FixSheet(block: Block, onMove: () -> Unit, onLines: () -> Unit, onName: () -> Unit, onDismiss: () -> Unit) {
    val place = blockPlaceName(block)
    FloatingSheet(place, onDismiss, subtitle = stringResource(R.string.pr_whats_wrong)) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionCard(CumbreIcons.Pin, stringResource(R.string.pr_fix_place), stringResource(R.string.pr_fix_place_note), onClick = onMove)
            if (block.isStone) OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_fix_lines), stringResource(R.string.pr_fix_lines_note), onClick = onLines)
            else OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_fix_place_name), stringResource(R.string.pr_fix_name_note), onClick = onName)
        }
    }
}

/** Lo que puede estar mal de la escuela entera. */
@Composable
internal fun FixSchoolSheet(name: String, onMove: () -> Unit, onName: () -> Unit, onStyle: () -> Unit, onDismiss: () -> Unit) =
    FloatingSheet(name, onDismiss, subtitle = stringResource(R.string.pr_whats_wrong)) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionCard(CumbreIcons.Pencil, stringResource(R.string.pr_fix_name), stringResource(R.string.pr_fix_name_note), onClick = onName)
            OptionCard(CumbreIcons.Sliders, stringResource(R.string.pr_fix_style), stringResource(R.string.pr_fix_style_note), onClick = onStyle)
            OptionCard(CumbreIcons.Pin, stringResource(R.string.pr_fix_place), stringResource(R.string.pr_fix_place_note), onClick = onMove)
        }
    }

/** Su nombre o, si no tiene, lo que es. */
@Composable
internal fun blockPlaceName(block: Block): String = when {
    block.isStone -> stoneName(block.name)
    block.name.isNotBlank() -> block.name.trim()
    else -> stringResource(if (block.type.equals("PARKING", ignoreCase = true)) R.string.pr_parking else R.string.pr_sector)
}

/** Nombre y notas de un parking o de un sector, con el sitio a la vista. */
@Composable
internal fun PlaceDetailsSheet(state: ProposalState, step: ProposeStep.PlaceDetails, sending: Sending, onSend: () -> Unit) {
    val parking = step.kind == PlaceKind.PARKING
    FloatingSheet(
        stringResource(if (parking) R.string.pr_new_parking else R.string.pr_new_sector), onDismiss = state::changePlace,
        subtitle = if (parking) null else stringResource(R.string.pr_sector_hint),
        footer = { SendFooter(sending, enabled = parking || state.placeName.isNotBlank(), onSend = onSend) }
    ) {
        PlaceRow(step.lat, step.lon, state::changePlace)
        FieldLabel(stringResource(if (parking) R.string.pr_name_optional else R.string.pr_name))
        SheetField(state.placeName, { state.placeName = ProposalTextLimits.name(it) }, stringResource(if (parking) R.string.pr_parking_example else R.string.pr_sector_example), properName = true)
        FieldLabel(stringResource(R.string.pr_notes))
        SheetField(
            state.placeNotes, { state.placeNotes = ProposalTextLimits.notes(it) }, stringResource(if (parking) R.string.pr_parking_notes_example else R.string.pr_sector_notes_example), maxLines = 5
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
internal fun NameSheet(title: String, current: String, sending: Sending, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(current) }
    val changed = name.isNotBlank() && name.trim() != current.trim()
    FloatingSheet(title, onDismiss, footer = { SendFooter(sending, changed, { onSend(name) }) }) {
        NowAndProposed(current.ifBlank { stringResource(R.string.pr_unknown) }) { SheetField(name, { name = ProposalTextLimits.name(it) }, stringResource(R.string.pr_name), properName = true) }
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
internal fun SentSheet(queued: Boolean, trusted: Boolean, onClose: () -> Unit, onAnother: (() -> Unit)? = null, onMyProposals: () -> Unit) {
    val (title, text) = when {
        queued -> R.string.pr_queued to R.string.pp_queued_note
        trusted -> R.string.pr_published to R.string.pr_published_note
        else -> R.string.pr_sent to R.string.pr_sent_note
    }
    FloatingSheet(stringResource(title), onClose, footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            onAnother?.let { WideButton(stringResource(R.string.pr_another), it, Modifier.fillMaxWidth(), icon = CumbreIcons.Plus) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton(stringResource(R.string.pr_my_proposals), onMyProposals, Modifier.weight(1.3f), WideButtonLook.Soft)
                WideButton(stringResource(R.string.pr_ok), onClose, Modifier.weight(1f), if (onAnother == null) WideButtonLook.Primary else WideButtonLook.Soft)
            }
        }
    }) { SheetNote(stringResource(text)) }
}
