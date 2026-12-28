package com.meteomontana.android.ui.components.floating

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor

// Piezas del rediseño «flotante»: todo lo que va suelto encima de un mapa. Un solo sitio para fondo, sombra y formas;
// las pantallas piden la pieza y no repiten medidas. Gemelo en iOS: `iosApp/iosApp/Floating/`.

/** Medidas comunes del rediseño. */
object Floating {
    /** Margen lateral de barras y tarjetas. */
    val Side: Dp = 12.dp
    val Gap: Dp = 8.dp
    val HeaderHeight: Dp = 48.dp
    val ControlHeight: Dp = 40.dp
    val HeaderShape: Shape = RoundedCornerShape(24.dp)
    val CardShape: Shape = RoundedCornerShape(20.dp)
}

/** Fondo de las barras: el papel de la app al 93 %, para que se intuya el mapa sin perder lectura. */
@Composable
fun floatingBarColor(): Color = MaterialTheme.colorScheme.background.copy(alpha = 0.93f)

/** Fondo de las tarjetas: blanco en claro, papel oscuro en oscuro. */
@Composable
fun floatingCardColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF211F19) else Color.White

/** Barra suelta: fondo casi opaco y sombra corta. */
@Composable
fun Modifier.floatingBar(shape: Shape = CircleShape): Modifier =
    this.shadow(3.dp, shape, clip = false).clip(shape).background(floatingBarColor())

/** Lo que se toca aquí, fuera de sus botones, no llega a lo que haya debajo. */
fun Modifier.stopsTaps(): Modifier = pointerInput(Unit) { detectTapGestures {} }

/** Tarjeta suelta sobre el mapa: opaca, redondeada y con más sombra que una barra. */
@Composable
fun Modifier.floatingCard(shape: Shape = Floating.CardShape): Modifier =
    this.shadow(6.dp, shape, clip = false).clip(shape).background(floatingCardColor())

/** Fila de cabecera: una sola cápsula con los iconos a la izquierda y la acción principal a la derecha. */
@Composable
fun FloatingHeader(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().floatingBar(Floating.HeaderShape).stopsTaps()
            .defaultMinSize(minHeight = Floating.HeaderHeight).padding(start = 3.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** Icono de la cabecera, con su número de pendientes si lo hay. */
@Composable
fun FloatingHeaderIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Long = 0,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    FloatingHeaderButton(onClick, modifier) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
        if (badge > 0) CountBadge(
            if (badge > 9) "9+" else badge.toString(), MaterialTheme.colorScheme.primary, Color.White,
            Modifier.align(Alignment.TopEnd).offset(x = (-1).dp, y = 4.dp)
        )
    }
}

/** El hueco de un icono de la cabecera con otra cosa dentro (un dibujo propio, un progreso); [content] lleva su descripción. */
@Composable
fun FloatingHeaderButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.size(width = 40.dp, height = 44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center, content = content
)

@Composable
private fun CountBadge(text: String, background: Color, content: Color, modifier: Modifier) {
    Box(
        modifier.defaultMinSize(minWidth = 17.dp, minHeight = 17.dp).clip(CircleShape).background(background).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = content, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 10.sp, platformStyle = NoFontPadding))
    }
}

/** Botón de texto en terracota: «Guardar nota», «Enviar»… */
@Composable
fun FloatingTextButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape).background(if (enabled) terraFillColor() else MaterialTheme.colorScheme.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 38.dp).padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, platformStyle = NoFontPadding)) }
}

/** Botón relleno de la cabecera («Aportar», «Crear», «Entreno»). */
@Composable
fun FloatingAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontFamily: androidx.compose.ui.text.font.FontFamily = Sans
) {
    Row(
        modifier.clip(CircleShape).background(terraFillColor()).clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 38.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        Text(
            label, color = Color.White, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, platformStyle = NoFontPadding)
        )
    }
}

/** Una opción de [FloatingSegmented]: con texto o, si [icon] no es nulo, solo con el icono (el texto queda de descripción). */
data class FloatingSegment<T>(val key: T, val label: String, val icon: ImageVector? = null, val modifier: Modifier = Modifier)

/** Selector de 2 a 5 opciones en una cápsula; la elegida, en terracota. */
@Composable
fun <T> FloatingSegmented(
    segments: List<FloatingSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth().floatingBar().padding(3.dp)) {
        segments.forEach { s ->
            val on = s.key == selected
            val fg = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                s.modifier.weight(if (s.icon != null) 0.7f else 1f).defaultMinSize(minHeight = 34.dp).clip(CircleShape)
                    .background(if (on) terraFillColor() else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab) { onSelect(s.key) }
                    .then(if (s.icon != null) Modifier.semantics { contentDescription = s.label } else Modifier)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (s.icon != null) Icon(s.icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                else FitText(
                    s.label, fg,
                    TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, platformStyle = NoFontPadding)
                )
            }
        }
    }
}

/** Botón redondo suelto (favoritos, filtros…). [count] pinta cuántos filtros hay puestos. */
@Composable
fun FloatingRoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    count: Int = 0
) {
    Box(modifier) {
        val base = if (active) Modifier.shadow(3.dp, CircleShape).clip(CircleShape).background(terraFillColor()) else Modifier.floatingBar()
        Box(
            base.size(Floating.ControlHeight).clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = description, tint = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        if (count > 0) CountBadge(
            count.toString(), MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.background,
            Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp)
        )
    }
}

/** Píldora suelta con texto y, si procede, icono detrás (chip de días, «Mostrar todo», «Para tu altura»…). */
@Composable
fun FloatingPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
    mono: Boolean = false,
    minHeight: Dp = Floating.ControlHeight,
    /** Solo el icono; [label] queda para el lector de pantalla. */
    iconOnly: Boolean = false,
    /** En vez de [leading]: una insignia propia (la S de un sector, la flecha del viento). Recibe el color del texto. */
    badge: (@Composable (Color) -> Unit)? = null
) {
    val fg = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    val base = if (active) Modifier.shadow(3.dp, CircleShape).clip(CircleShape).background(terraFillColor()) else Modifier.floatingBar()
    Row(
        modifier.then(base).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minWidth = if (iconOnly) minHeight else Dp.Unspecified, minHeight = minHeight)
            .padding(start = if (badge != null) 6.dp else if (leading != null) 10.dp else 13.dp, end = if (iconOnly) 10.dp else if (trailing != null) 8.dp else 13.dp),
        horizontalArrangement = Arrangement.spacedBy(if (badge != null) 6.dp else 4.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        badge?.invoke(fg)
        if (leading != null) Icon(leading, contentDescription = if (iconOnly) label else null, tint = fg, modifier = Modifier.size(18.dp))
        if (!iconOnly) Text(
            label, color = fg, maxLines = 1, softWrap = false,
            style = TextStyle(
                fontFamily = if (mono) Mono else Sans, fontWeight = if (mono) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = if (mono) 11.sp else 12.5.sp, letterSpacing = if (mono) 0.6.sp else 0.sp, platformStyle = NoFontPadding
            )
        )
        if (trailing != null) Icon(trailing, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
    }
}

/** Un botón de la columna de controles del mapa. */
data class MapControl(val icon: ImageVector, val description: String, val onClick: () -> Unit, val tint: Color? = null)

/** Columna de controles del mapa: ampliar, capas, dónde estoy… */
@Composable
fun FloatingMapControls(controls: List<MapControl>, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.width(42.dp).shadow(4.dp, shape, clip = false).clip(shape).background(MaterialTheme.colorScheme.background)) {
        controls.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
            Box(
                Modifier.size(42.dp).clickable(role = Role.Button, onClickLabel = c.description, onClick = c.onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(c.icon, contentDescription = c.description, tint = c.tint ?: MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(21.dp))
            }
        }
    }
}

/** Con el mapa a pantalla completa, la lista se queda en esta barra: el título, un resumen y tocar para volver. */
@Composable
fun FloatingMiniBar(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().floatingCard().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = com.meteomontana.android.ui.theme.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, platformStyle = NoFontPadding)
            )
            Text(
                subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Sans, fontSize = 13.sp, platformStyle = NoFontPadding)
            )
        }
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
        }
    }
}

/** Píldora centrada sobre el arranque de la lista: «16 escuelas ⌄» o, en terracota, «3 debajo de la lista ⌄». */
@Composable
fun FloatingCountPill(label: String, highlighted: Boolean, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, leading: ImageVector? = null) {
    Row(
        modifier.shadow(4.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.background)
            .clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 34.dp).padding(start = 14.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        Text(
            label, maxLines = 1,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, platformStyle = NoFontPadding)
        )
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}
