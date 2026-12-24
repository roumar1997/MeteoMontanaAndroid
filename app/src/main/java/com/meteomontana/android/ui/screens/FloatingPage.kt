package com.meteomontana.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.components.LocalSheetChrome
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.SheetInsets
import com.meteomontana.android.ui.components.bleedInto
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.screens.detail.BackIcon
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.Sans

/**
 * Página de tarjetas que se abre encima de las pestañas: título, iconos, contenido que se desliza y, si hay [footer], lo
 * que se queda fijo abajo. Sin pie, el contenido pasa por detrás de la barra de pestañas. ([FullPage] es lo mismo en ventana aparte.)
 */
@Composable
internal fun FloatingPage(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val bars = LocalSheetInsets.current
    val behindBar = if (footer == null) Modifier.bleedInto(SheetInsets(bottom = bars.bottom)) else Modifier
    Column(Modifier.fillMaxSize().then(behindBar).background(MaterialTheme.colorScheme.background).consumeWindowInsets(PaddingValues(bottom = bars.bottom)).imePadding()) {
        PageTop(title, onBack, actions)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)
                .padding(top = 2.dp, bottom = 20.dp + if (footer == null) bars.bottom else 0.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content
        )
        if (footer != null) PageFoot(footer)
    }
}

/** [FloatingPage] para listas largas: el contenido se pinta según se desliza y pasa por detrás de la barra de pestañas. */
@Composable
internal fun FloatingListPage(
    title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, footer: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit
) {
    val bars = LocalSheetInsets.current
    val behindBar = if (footer == null) Modifier.bleedInto(SheetInsets(bottom = bars.bottom)) else Modifier
    Column(Modifier.fillMaxSize().then(behindBar).background(MaterialTheme.colorScheme.background).consumeWindowInsets(PaddingValues(bottom = bars.bottom)).imePadding()) {
        PageTop(title, onBack, actions)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 20.dp + if (footer == null) bars.bottom else 0.dp), content = content
        )
        if (footer != null) PageFoot(footer)
    }
}

@Composable
private fun PageTop(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BackIcon(onBack)
        Box(Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp)) { FitText(title, MaterialTheme.colorScheme.onBackground, rowTitle(20)) }
        actions()
    }

@Composable
private fun PageFoot(footer: @Composable () -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Box(Modifier.fillMaxWidth().liftsBubble().padding(horizontal = 12.dp, vertical = 10.dp)) { footer() }
}

/** La burbuja del asistente se sube lo que mide esto, para no tapar los botones del pie. */
@Composable
private fun Modifier.liftsBubble(): Modifier {
    val chrome = LocalSheetChrome.current
    val density = LocalDensity.current
    val owner = remember { Any() }
    DisposableEffect(owner) { onDispose { chrome.release(owner) } }
    return onSizeChanged { chrome.lift(owner, with(density) { it.height.toDp() }) }
}

/** Tarjeta de una página, con su rótulo y, si hace falta, algo a la derecha de él. */
@Composable
internal fun PageCard(
    title: String? = null, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit
) = Column(modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
        PageLabel(title, Modifier.weight(1f))
        trailing?.invoke()
    }
    content()
}

@Composable
internal fun PageLabel(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp
)
