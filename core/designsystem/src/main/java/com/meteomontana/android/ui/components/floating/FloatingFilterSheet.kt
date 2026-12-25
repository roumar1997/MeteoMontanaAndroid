package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.components.SheetSystemBars
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.Terra
import com.meteomontana.android.ui.theme.terraFillColor
import kotlin.math.roundToInt

// La ÚNICA hoja de filtros de la app (escuelas, vías, rocódromos, quedadas): secciones con pastillas y, siempre a la
// vista, el botón que dice cuántos resultados hay con lo elegido.

/** Permite a cada sección anunciar dónde está, para abrir la hoja justo en una. */
class FilterSheetScope internal constructor(internal val positions: MutableMap<String, Float>, column: ColumnScope) : ColumnScope by column

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingFilterSheet(
    title: String,
    resultLabel: String,
    clearLabel: String,
    canClear: Boolean,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    /** Id de la sección por la que se entra (tocando su chip). */
    focus: String? = null,
    content: @Composable FilterSheetScope.() -> Unit
) {
    val scroll = rememberScrollState()
    val positions = remember { mutableStateMapOf<String, Float>() }
    val target = focus?.let { positions[it] }
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(target) {
        if (target != null && !arrived) { arrived = true; scroll.animateScrollTo(target.roundToInt()) }
    }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keepOpen = keepSheetOpen(state)
    ModalBottomSheet(
        // Con el teclado abierto o mucho contenido, llega hasta la hora, no por debajo de ella.
        modifier = Modifier.statusBarsPadding(), onDismissRequest = onDismiss, sheetState = state,
        containerColor = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null
    ) {
        SheetSystemBars()
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding)
            )
            if (canClear) Text(
                clearLabel, color = MaterialTheme.colorScheme.primary, fontFamily = Sans, fontSize = 14.sp,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClear).padding(horizontal = 10.dp, vertical = 10.dp)
            )
        }
        Column(keepOpen.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 16.dp)) {
            FilterSheetScope(positions, this).content()
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding()
                .clip(CircleShape).background(terraFillColor()).clickable(role = Role.Button, onClick = onDismiss)
                .defaultMinSize(minHeight = 46.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(resultLabel, color = Color.White, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Pastillas seguidas que saltan de línea si no caben. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }

/** Sección de la hoja: rótulo y sus pastillas, que saltan de línea si no caben. */
@Composable
fun FilterSheetScope.FilterSection(id: String, title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().onGloballyPositioned { positions[id] = it.positionInParent().y }.padding(top = 14.dp)) {
        Text(
            title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp, modifier = Modifier.padding(bottom = 7.dp)
        )
        PillFlow(content = content)
    }
}

/** Pastilla de elección dentro de una hoja o de una tarjeta. */
@Composable
fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(CircleShape).background(if (selected) terraFillColor() else MaterialTheme.colorScheme.surface)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, platformStyle = NoFontPadding)
        )
    }
}

/**
 * Tramo de grados con dos tiradores sobre la escala de colores de la app. [from] y [to] son posiciones de [colors]; lo de
 * fuera del tramo se apaga.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GradeRangeBar(
    colors: List<Color>,
    from: Int,
    to: Int,
    onChange: (Int, Int) -> Unit,
    descriptionFrom: String,
    descriptionTo: String,
    modifier: Modifier = Modifier
) {
    val last = colors.lastIndex.coerceAtLeast(1)
    var range by remember(from, to) { mutableStateOf(from.toFloat()..to.toFloat()) }
    val lo = range.start.roundToInt()
    val hi = range.endInclusive.roundToInt()
    RangeSlider(
        value = range,
        onValueChange = { range = it },
        onValueChangeFinished = { onChange(lo, hi) },
        valueRange = 0f..last.toFloat(),
        steps = (last - 1).coerceAtLeast(0),
        modifier = modifier.fillMaxWidth(),
        startThumb = { Thumb(descriptionFrom) },
        endThumb = { Thumb(descriptionTo) },
        track = { _: RangeSliderState ->
            Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                colors.forEachIndexed { i, c -> Box(Modifier.weight(1f).height(10.dp).background(c.copy(alpha = if (i in lo..hi) 1f else 0.22f))) }
            }
        }
    )
}

@Composable
private fun Thumb(description: String) {
    Box(
        Modifier.size(28.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(Terra).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White)) }
}
