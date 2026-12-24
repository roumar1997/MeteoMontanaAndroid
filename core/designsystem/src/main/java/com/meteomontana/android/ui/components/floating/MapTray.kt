package com.meteomontana.android.ui.components.floating

import com.meteomontana.android.ui.components.BubbleRoom
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.meteomontana.android.ui.components.LocalBubbleLift
import com.meteomontana.android.ui.components.LocalTabBarInset
import kotlin.math.roundToInt

/** Estado de la bandeja: la lista y si el mapa está solo. */
@Stable
class MapTrayState(val list: LazyListState, mapOnly: Boolean) {
    var mapOnly by mutableStateOf(mapOnly)

    /** Alto de los controles, medido (cambia con el tamaño de letra y con lo que se despliegue). */
    internal var controlsPx by mutableIntStateOf(0)

    /** Ya se sabe cuánto tapan los controles: antes de eso no se puede encuadrar el mapa. */
    val measured: Boolean get() = controlsPx > 0

    internal var geometry by mutableStateOf<MapTrayGeometry?>(null)

    /** Lleva el elemento [index] justo debajo del mapa plegado, con el mapa a la vista. */
    suspend fun reveal(index: Int, gapPx: Int = 0) {
        mapOnly = false
        val g = geometry ?: return
        list.animateScrollToItem(index, (g.listTop - g.clipTop(1f)).roundToInt() - gapPx)
    }

    /** Pliega el mapa para dejar sitio a la lista (por ejemplo, al escribir en el buscador). */
    suspend fun collapse() {
        mapOnly = false
        val g = geometry ?: return
        if (scrolled(g.travel) < g.travel) list.animateScrollToItem(0, g.travel.roundToInt())
    }

    /** Lo deslizado, con tope: a partir del segundo elemento ya está todo plegado. */
    internal fun scrolled(travel: Float): Float =
        if (list.firstVisibleItemIndex > 0) travel else list.firstVisibleItemScrollOffset.toFloat().coerceAtMost(travel)
}

@Composable
fun rememberMapTrayState(): MapTrayState {
    val list = rememberLazyListState()
    var saved by rememberSaveable { mutableStateOf(false) }
    val state = remember(list) { MapTrayState(list, saved) }
    saved = state.mapOnly
    return state
}

/** Franjas del mapa tapadas por controles y lista: el encuadre se hace dentro de lo que queda. */
data class MapInsets(val top: Dp, val bottom: Dp)

/**
 * Pantalla con el mapa detrás de todo y las tarjetas flotando encima (rediseño «flotante»).
 *
 * - [map] ocupa la pantalla entera y se queda con los toques de la ventana libre: la lista solo responde desde su primer
 *   elemento (el recorte de la capa también recorta los toques).
 * - [header] se esconde al deslizar; [controls] se queda.
 * - Con [MapTrayState.mapOnly] la lista desaparece y sale [miniBar].
 *
 * Todo se mide: con letra grande o en un móvil bajo cambian los altos y el reparto se recalcula.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapTrayScaffold(
    state: MapTrayState,
    map: @Composable BoxScope.(MapInsets) -> Unit,
    mapControls: @Composable (collapsed: Boolean) -> Unit,
    header: @Composable () -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
    miniBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    listModifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val density = LocalDensity.current
    val bottomInset = LocalTabBarInset.current
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val full = maxHeight
        // 226 dp en un móvil de 844 de alto: la misma proporción en cualquier otro, con topes para los muy bajos o altos.
        val window = (full * 0.268f).coerceIn(150.dp, 280.dp)
        val geometry = with(density) {
            MapTrayGeometry(
                controls = state.controlsPx.toFloat(), header = (Floating.HeaderHeight + Floating.Gap).toPx(),
                window = window.toPx(), shrink = (window * 0.425f).toPx(), pill = 34.dp.toPx()
            )
        }
        androidx.compose.runtime.SideEffect { state.geometry = geometry }
        val progress = { geometry.progress(state.scrolled(geometry.travel)) }
        val controlsDp = with(density) { state.controlsPx.toDp() }
        val insets = if (state.mapOnly) MapInsets(controlsDp, bottomInset + 70.dp)
        else MapInsets(controlsDp, (full - controlsDp - window + 40.dp).coerceAtLeast(0.dp))

        // El mapa es algo más alto que la pantalla: al plegar sube y no puede enseñar el borde.
        val extra = with(density) { (geometry.travel / 2f).toDp() }
        Box(
            Modifier.fillMaxWidth().requiredHeight(full + extra * 2)
                .graphicsLayer { translationY = if (state.mapOnly) 0f else geometry.mapShift(progress()) }
        ) { map(MapInsets(insets.top + extra, insets.bottom + extra)) }

        AnimatedVisibility(!state.mapOnly, enter = fadeIn(), exit = fadeOut()) {
            TrayList(state, geometry, progress, isRefreshing, onRefresh, listModifier, bottomInset, content)
        }

        StatusBarShade()
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().onControlsMeasured(state, geometry.header, progress).statusBarsPadding().padding(top = 6.dp)
            ) {
                Box(Modifier.collapsing(geometry.header) { if (state.mapOnly) 0f else progress() }.padding(horizontal = Floating.Side)) { header() }
                Column(Modifier.fillMaxWidth().padding(horizontal = Floating.Side), content = controls)
            }
            Box(Modifier.align(Alignment.End).padding(end = 10.dp, top = 6.dp)) {
                val collapsed by remember(state, geometry) {
                    androidx.compose.runtime.derivedStateOf { !state.mapOnly && progress() > 0.25f }
                }
                mapControls(collapsed)
            }
        }
        val lift = LocalBubbleLift.current
        androidx.compose.runtime.DisposableEffect(state.mapOnly) {
            lift.value = if (state.mapOnly) 66.dp else 0.dp
            onDispose { lift.value = 0.dp }
        }
        if (state.mapOnly) Box(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = Floating.Side).padding(bottom = bottomInset + 10.dp)
        ) { miniBar() }
        overlay()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrayList(
    state: MapTrayState,
    geometry: MapTrayGeometry,
    progress: () -> Float,
    isRefreshing: Boolean,
    onRefresh: (() -> Unit)?,
    listModifier: Modifier,
    bottomInset: Dp,
    content: LazyListScope.() -> Unit
) {
    val density = LocalDensity.current
    val pull = rememberPullToRefreshState()
    val fade = with(density) { 18.dp.toPx() }
    Box(
        Modifier.fillMaxSize()
            .then(if (onRefresh != null) Modifier.pullToRefresh(isRefreshing, pull, onRefresh = onRefresh) else Modifier)
    ) {
        LazyColumn(
            state = state.list,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    val scrolled = state.scrolled(geometry.travel)
                    clip = true
                    shape = BelowShape(geometry.touchTop(scrolled))
                    compositingStrategy = if (scrolled > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }
                .drawWithContent {
                    drawContent()
                    if (state.scrolled(geometry.travel) > 0f) {
                        val top = geometry.clipTop(progress())
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = top, endY = top + fade),
                            topLeft = Offset(0f, top), size = Size(size.width, fade), blendMode = BlendMode.DstIn
                        )
                    }
                }
                .then(listModifier),
            contentPadding = PaddingValues(top = with(density) { geometry.listTop.toDp() }, bottom = bottomInset + BubbleRoom),
            content = content
        )
        if (onRefresh != null) PullToRefreshDefaults.Indicator(
            state = pull, isRefreshing = isRefreshing,
            modifier = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, geometry.controls.roundToInt()) }
        )
    }
}

/** Todo lo que queda por debajo de [top]: recorta lo que se pinta y, con ello, los toques. */
private data class BelowShape(val top: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(0f, top.coerceIn(0f, size.height), size.width, size.height))
}

/** Pliega la cabecera sin volver a componer: solo cambia el alto que ocupa y su opacidad. */
private fun Modifier.collapsing(height: Float, progress: () -> Float): Modifier = this
    .graphicsLayer { alpha = (1f - progress() * 1.4f).coerceIn(0f, 1f) }
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val k = progress()
        val visible = (height * (1f - k)).roundToInt()
        // Plegada no se coloca: así tampoco recibe toques.
        layout(placeable.width, visible) { if (k < 0.6f) placeable.place(0, visible - height.roundToInt()) }
    }

/** Guarda el alto de los controles SIN el pliegue: si no, plegar cambiaría la medida que decide el pliegue. */
private fun Modifier.onControlsMeasured(state: MapTrayState, header: Float, progress: () -> Float): Modifier =
    this.onSizeChanged {
        val k = if (state.mapOnly) 0f else progress()
        val value = (it.height + header * k).roundToInt()
        if (kotlin.math.abs(value - state.controlsPx) > 1) state.controlsPx = value
    }
