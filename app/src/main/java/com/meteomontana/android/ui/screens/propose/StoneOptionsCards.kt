package com.meteomontana.android.ui.screens.propose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.util.Aspect
import com.meteomontana.android.ui.components.CompassDial
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.rememberDeviceHeading
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.CatalogLabels

/** Piedra suelta o muro: el muro se dibuja como una línea en el mapa y sus líneas se numeran en un sentido. */
@Composable
internal fun ShapeCard(editor: StoneFacesEditor, traced: Boolean, onTrace: () -> Unit) {
    PageCard(stringResource(R.string.pr_shape)) {
        Pills {
            ChoicePill(stringResource(R.string.pr_shape_stone), !editor.isWall, { editor.geometry = "POINT" })
            ChoicePill(stringResource(R.string.pr_shape_wall), editor.isWall, { editor.geometry = "LINE" })
        }
        if (!editor.isWall) SheetNote(stringResource(R.string.pr_shape_note)) else {
            SheetNote(stringResource(R.string.pr_wall_note))
            Pills {
                ChoicePill(stringResource(R.string.pr_ltr), !editor.descending, { editor.direction = "LTR" })
                ChoicePill(stringResource(R.string.pr_rtl), editor.descending, { editor.direction = "RTL" })
            }
            if (editor.wallPoints >= 2) Text(
                if (traced) pluralStringResource(R.plurals.pr_points, editor.wallPoints, editor.wallPoints) else stringResource(R.string.pr_wall_kept),
                color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontSize = 14.sp
            )
            WideButton(stringResource(if (editor.wallPoints >= 2) R.string.pr_retrace else R.string.pr_trace), onTrace, Modifier.fillMaxWidth(), WideButtonLook.Soft)
        }
    }
}

/** Bloque o vía. */
@Composable
internal fun StoneKindCard(editor: StoneFacesEditor) {
    PageCard(stringResource(R.string.pr_kind)) {
        Pills {
            ChoicePill(stringResource(R.string.pr_style_boulder), editor.discipline == "BOULDER", { editor.discipline = "BOULDER" })
            ChoicePill(stringResource(R.string.pr_style_route), editor.discipline == "ROUTE", { editor.discipline = "ROUTE" })
        }
    }
}

/** En qué sector está. Solo al crearla: después se cambia desde su ficha. */
@Composable
internal fun StoneSectorCard(stone: BoulderDraft, sectors: List<Block>, guessed: Boolean, onPick: (String?) -> Unit) {
    if (sectors.isNotEmpty()) PageCard(stringResource(R.string.pr_which_sector)) {
        Pills {
            ChoicePill(stringResource(R.string.pr_no_sector), stone.sectorBlockId == null, { onPick(null) })
            sectors.forEach { s -> ChoicePill(s.name.trim(), stone.sectorBlockId == s.id, { onPick(s.id) }) }
        }
        if (guessed) SheetNote(stringResource(R.string.pr_sector_guessed))
    }
}

/** Hacia dónde mira la piedra y, si tiene varias fotos, la de la foto elegida. La brújula ayuda; lo elige la persona. */
@Composable
internal fun StoneAspectPicker(stone: BoulderDraft, face: Int) {
    val heading = rememberDeviceHeading(stepDegrees = 2f)
    PageCard(stringResource(R.string.pr_aspect)) {
        if (heading != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CompassDial(heading, Modifier.size(60.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.pr_looking_at, CatalogLabels.aspect(Aspect.fromDegrees(heading)), Aspect.degreesLabel(heading)),
                    color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontSize = 14.sp
                )
                SheetNote(stringResource(R.string.pr_looking_hint))
            }
        }
        AspectPills(stone.orientation) { stone.orientation = it }
        if (stone.faces.size > 1) stone.faces.getOrNull(face)?.let { current ->
            SheetNote(stringResource(R.string.pr_aspect_photo, face + 1))
            AspectPills(current.orientation) { picked -> stone.faces = stone.faces.mapIndexed { i, f -> if (i == face) f.copy(orientation = picked) else f } }
        }
    }
}

@Composable
private fun AspectPills(selected: String?, onPick: (String?) -> Unit) = Pills {
    Aspect.ALL.forEach { a -> ChoicePill(CatalogLabels.aspect(a), a == selected, { onPick(if (a == selected) null else a) }) }
}
