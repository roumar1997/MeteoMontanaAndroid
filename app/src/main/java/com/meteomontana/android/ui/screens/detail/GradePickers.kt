@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.util.GradeRange
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.theme.Spacing
import com.meteomontana.android.ui.theme.gradeChipColor
import com.meteomontana.android.ui.theme.gradeStyle

/**
 * Selector de grado como GRID DE CHIPS de un toque — sustituye al desplegable
 * de 24 opciones (abrir + scroll + tap fino era la interacción más torpe del
 * flujo, y es la más repetida: una vez por vía). Cada chip va coloreado con
 * el MISMO código de color por dificultad que pintan los topos (gradeStyle),
 * así el usuario ve la escala completa de un vistazo. Tocar el chip
 * seleccionado lo deselecciona (el grado es opcional).
 */
@Composable
fun GradeChipsGrid(
    selected: String?,
    onSelect: (String?) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        BOULDER_GRADES.forEach { grade ->
            // gradeChipColor (no gradeStyle.stroke): fuera de la foto, el negro
            // de ≥8a y el blanco de ≤5c+ no se ven en modo oscuro.
            val gs = gradeStyle(grade).copy(stroke = gradeChipColor(grade))
            // Grado DOBLE: tocando dos grados queda "7a/7a+" (rango, como en las
            // guías de papel). Las reglas viven en GradeRange, del shared, así
            // que Android e iOS se comportan igual.
            val sel = GradeRange.contains(selected, grade)
            val bg = if (sel) gs.stroke else gs.stroke.copy(alpha = 0.16f)
            val fg = when {
                !sel -> MaterialTheme.colorScheme.onSurface
                gs.dark -> Color.Black
                else -> Color.White
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .then(
                        if (sel) Modifier.border(2.dp, MaterialTheme.colorScheme.onBackground, RoundedCornerShape(9.dp))
                        else Modifier.border(1.dp, if (gs.dark) MaterialTheme.colorScheme.outline else gs.stroke.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                    )
                    .clickable { onSelect(GradeRange.toggle(selected, grade)) }
                    .defaultMinSize(minWidth = 40.dp)
                    .padding(horizontal = Spacing.xs, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(grade.uppercase(), style = MaterialTheme.typography.labelLarge, color = fg)
            }
        }
    }
}

/** Siglas de inicio que viajan al proponer. */
private val START_TYPES = listOf("PIE", "SIT", "SEMI", "LANCE", "TRAV")

/** Cómo se sale de la línea. Tocar el elegido lo quita. */
@Composable
fun StartTypeChips(selected: String?, onSelect: (String?) -> Unit) = Pills {
    START_TYPES.forEach { code -> ChoicePill(startTypeLabel(code).orEmpty(), code == selected, { onSelect(if (code == selected) null else code) }) }
}
