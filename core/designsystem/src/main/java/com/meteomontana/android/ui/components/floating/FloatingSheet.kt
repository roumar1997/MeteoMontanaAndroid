package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.statusBarsPadding
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.meteomontana.android.ui.components.SheetSystemBars
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Hoja que sube desde abajo: título y lo que sea. La usan los menús, las capas del mapa y las fichas cortas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    /** Lo que se queda fijo abajo (escribir, guardar); sube con el teclado. */
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keepOpen = keepSheetOpen(state)
    ModalBottomSheet(
        // Con el teclado abierto o mucho contenido, llega hasta la hora, no por debajo de ella.
        modifier = Modifier.statusBarsPadding(), onDismissRequest = onDismiss, sheetState = state,
        containerColor = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null
    ) {
        SheetSystemBars()
        Column(keepOpen.fillMaxWidth().imePadding().navigationBarsPadding()) {
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                    .padding(top = 18.dp, bottom = if (footer == null) 16.dp else 8.dp)
            ) {
                Text(
                    title, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(bottom = 4.dp),
                    style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding)
                )
                if (!subtitle.isNullOrBlank()) SheetNote(subtitle)
                content()
            }
            if (footer != null) Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { footer() }
        }
    }
}

/** Texto menudo dentro de una hoja. */
@Composable
fun SheetNote(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp)
)

/** Una fila de la hoja: icono, qué hace y, a la derecha, un dato corto; si no cabe al lado, el dato baja a la línea siguiente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.padding(end = 8.dp), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 15.5.sp, lineHeight = 20.sp))
            if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp))
        }
        trailing?.invoke()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
}

/** Fila que se enciende y se apaga, con su marca redonda a la derecha. */
@Composable
fun SheetToggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) = SheetAction(icon, label, onClick, trailing = {
    Icon(
        if (on) Icons.Filled.CheckCircle else CumbreIcons.Circle, contentDescription = null,
        tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp)
    )
})
