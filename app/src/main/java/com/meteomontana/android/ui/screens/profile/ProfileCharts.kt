package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.ui.components.floating.floatingCardColor
import kotlin.math.abs
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.usecase.journal.ClimbCharts
import com.meteomontana.android.ui.components.EasyGrade
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.gradeChipStyle

/** Una columna del gráfico: lo que mide, de qué color y qué pone debajo. */
internal data class ChartColumn(val key: String, val label: String, val count: Int, val color: Color)

private const val TALLEST = 78f
private const val SHORTEST = 5f

/** Columnas que se pueden tocar. La elegida lleva detrás una banda; a cero, una raya. Si no caben, se desliza. */
@Composable
internal fun ColumnChart(columns: List<ChartColumn>, selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier, fade: Boolean = false) {
    val top = columns.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val slot = (maxWidth / columns.size).coerceAtLeast(26.dp)
        val scroll = rememberScrollState()
        // Con el gráfico deslizable se empieza por el final: lo más duro es lo que más se mira.
        LaunchedEffect(scroll.maxValue, columns.size) { if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue) }
        Row(Modifier.horizontalScroll(scroll).height(126.dp)) {
            columns.forEach { c ->
                val on = c.key == selected
                Column(
                    Modifier.width(slot).fillMaxHeight().padding(horizontal = 1.5.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .selectable(on, enabled = c.count > 0, role = Role.Button) { onSelect(c.key) }
                        .semantics { contentDescription = "${c.label}: ${c.count}" }.padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (c.count > 0) FitText(c.count.toString(), MaterialTheme.colorScheme.onBackground, chartText(FontWeight.SemiBold))
                    Bar(c, top, dimmed = fade && !on)
                    FitText(c.label, if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant, chartText(if (on) FontWeight.Bold else FontWeight.Medium))
                }
            }
        }
    }
}

@Composable
private fun Bar(c: ChartColumn, top: Int, dimmed: Boolean) {
    val height = if (c.count == 0) 2f else (c.count * TALLEST / top).coerceAtLeast(SHORTEST)
    Box(
        Modifier.padding(top = 4.dp, bottom = 5.dp).fillMaxWidth(0.72f).height(height.dp).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 1.dp, bottomEnd = 1.dp))
            .background(if (c.count == 0) MaterialTheme.colorScheme.outline else if (dimmed) c.color.copy(alpha = 0.45f) else c.color)
    )
}

private fun chartText(weight: FontWeight) = TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = 11.sp, platformStyle = NoFontPadding)

/** Un filo alrededor de lo que no se distinguiría de la tarjeta: las presas blancas de día, las negras de noche. */
@Composable
internal fun Modifier.edgeIfFaint(color: Color, shape: Shape = RectangleShape): Modifier {
    val card = floatingCardColor()
    val near = maxOf(abs(card.red - color.red), abs(card.green - color.green), abs(card.blue - color.blue)) < FAINT
    return if (near) border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), shape) else this
}

private const val FAINT = 0.12f

/** Barra fina y redonda de cuánto es algo respecto a lo que más hay. */
@Composable
internal fun ShareBar(part: Int, top: Int, color: Color, modifier: Modifier = Modifier) =
    Box(modifier.height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)) {
        if (part > 0) Box(Modifier.fillMaxHeight().fillMaxWidth((part.toFloat() / top.coerceAtLeast(1)).coerceIn(0.03f, 1f)).clip(CircleShape).background(color).edgeIfFaint(color, CircleShape))
    }

/** El color de un grado en gráficos y barras; los fáciles, hueso (en blanco no se verían). */
@Composable
internal fun gradeBarColor(grade: String?): Color = gradeChipStyle(grade).let { if (it.dark) EasyGrade else it.stroke }

/** Lo que se lee bajo la columna: «≤5+» para todo lo fácil. */
internal fun columnLabel(key: String): String = if (key == ClimbCharts.EASY) "≤5+" else key.uppercase()
