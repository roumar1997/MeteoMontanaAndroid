package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.PillFlow
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.terraFillColor

/** Lo que se lee en la tarjeta de un punto: nombre, una línea con lo esencial y, si acaso, una etiqueta de color. */
class PinCardText(val title: String, val detail: String, val tag: Pair<String, Color>? = null)

/** Un botón de la tarjeta de un punto. */
class PinCardAction(val label: String, val onClick: () -> Unit)

/**
 * La tarjeta de un punto tocado en el mapa, allí mismo (Álvaro, 2026-12-25): qué es, entrar, cómo llegar y lo que toque. Tocarla
 * también entra. Igual en Escuelas, Vías y bloques, Rocódromos y Quedadas.
 */
@Composable
internal fun PinCard(
    text: PinCardText, spot: Pair<Double, Double>, open: PinCardAction, onClose: () -> Unit, extra: PinCardAction? = null, icon: @Composable () -> Unit
) = Column(
    Modifier.fillMaxWidth().floatingCard().clickable(onClick = open.onClick).testTag("pin_card").padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        icon()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text.title, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, platformStyle = NoFontPadding)
            )
            if (text.detail.isNotEmpty()) Text(text.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp)
            text.tag?.let { (label, color) -> Text(label, color = color, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(CumbreIcons.Close, stringResource(com.meteomontana.android.core.ui.R.string.common_close), Modifier.size(19.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val context = LocalContext.current
    PillFlow {
        CardPill(open, primary = true)
        CardPill(PinCardAction(stringResource(R.string.fl_menu_directions)) { openDirections(context, spot.first, spot.second) })
        extra?.let { CardPill(it) }
    }
}

@Composable
private fun CardPill(action: PinCardAction, primary: Boolean = false) = Box(
    Modifier.clip(CircleShape).background(if (primary) terraFillColor() else MaterialTheme.colorScheme.surface)
        .clickable(role = Role.Button, onClick = action.onClick).defaultMinSize(minHeight = 40.dp).padding(horizontal = 12.dp, vertical = 9.dp),
    contentAlignment = Alignment.Center
) {
    Text(
        action.label, color = if (primary) Color.White else MaterialTheme.colorScheme.onBackground,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, textAlign = TextAlign.Center, platformStyle = NoFontPadding)
    )
}

/** El dibujo de lo que no lleva nota: un rocódromo, unas quedadas. */
@Composable
internal fun PinCardIcon(res: Int, tint: Color) = Box(
    Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center
) { Icon(painterResource(res), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp)) }
