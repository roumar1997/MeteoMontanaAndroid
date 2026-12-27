package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor

/** Preguntar antes de algo que no se deshace. Cerrar la hoja es decir que no. */
@Composable
fun ConfirmSheet(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    FloatingSheet(title, onDismiss, footer = {
        WideButton(confirm, { onDismiss(); onConfirm() }, Modifier.fillMaxWidth(), look = WideButtonLook.Danger)
    }) { SheetNote(text) }

/** Cómo se ve un [WideButton]: lo principal, algo secundario o algo que no se deshace. */
enum class WideButtonLook { Primary, Soft, Danger }

/** Botón ancho del pie de una página o de una hoja. */
@Composable
fun WideButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, look: WideButtonLook = WideButtonLook.Primary, enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val background = when (look) {
        WideButtonLook.Primary -> terraFillColor()
        WideButtonLook.Soft -> MaterialTheme.colorScheme.surface
        WideButtonLook.Danger -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
    }
    val color = if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant else when (look) {
        WideButtonLook.Primary -> Color.White
        WideButtonLook.Soft -> MaterialTheme.colorScheme.onBackground
        WideButtonLook.Danger -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier.clip(CircleShape).background(if (enabled) background else MaterialTheme.colorScheme.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 46.dp).padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
            Text(label, color = color, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
    }
}
