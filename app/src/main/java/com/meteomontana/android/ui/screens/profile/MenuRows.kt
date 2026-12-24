package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans

/** Tarjeta de filas que se tocan. */
@Composable
internal fun MenuCard(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 14.dp, vertical = 4.dp), content = content)

/** El nombre de un grupo de tarjetas, fuera de ellas. */
@Composable
internal fun MenuTitle(text: String, note: String? = null) = Column(Modifier.padding(start = 4.dp, top = 6.dp)) {
    Text(text, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
    if (note != null) Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))
}

@Composable
internal fun MenuLine() = HorizontalDivider(color = MaterialTheme.colorScheme.outline)

/** Icono, qué es, un dato corto y a dónde lleva. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MenuRow(
    icon: ImageVector, label: String, onClick: () -> Unit, detail: String? = null, tint: Color = MaterialTheme.colorScheme.primary,
    labelColor: Color = MaterialTheme.colorScheme.onBackground, trailing: @Composable () -> Unit = { MenuChevron() }
) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    Icon(icon, null, Modifier.size(22.dp), tint = tint)
    // El dato va a la derecha si caben los dos; si no, debajo.
    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.padding(end = 12.dp), color = labelColor, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp))
        if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))
    }
    trailing()
}

@Composable
internal fun MenuChevron() = Icon(CumbreIcons.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)

/** Elegido o no, en una lista de la que se elige uno. */
@Composable
internal fun MenuMark(on: Boolean) = Icon(
    if (on) CumbreIcons.CheckCircle else CumbreIcons.Circle, null, Modifier.size(22.dp), tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
)
