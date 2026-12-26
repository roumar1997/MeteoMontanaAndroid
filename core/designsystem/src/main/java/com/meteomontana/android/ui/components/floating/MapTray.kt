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

    /** Alto de la tarjeta del punto tocado; 0 si no hay. */
    internal var cardPx by mutableIntStateOf(0)

    internal var geometry by mutableStateOf<MapTrayGeometry?>(null)

    /** Lleva el elemento [index] justo debajo del mapa plegado, con el mapa a la vista. */
    suspend fun reveal(index: Int, gapPx: Int = 0) {
        mapOnly = false
        val g = geometry ?: return
        list.animateScrollToItem(index, (g.listTop - g.clipTop).roundToInt() - gapPx)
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

/** Mapa que queda siempre a la vista encima de la tarjeta de un punto: cabe el punto elegido con su nombre. */
private val PinRoom = 96.dp
private val MiniBarRoom = 70.dp

/**
 * Pantalla con el mapa detrás de todo y las tarjetas flotando encima (rediseño «flotante»).
 *
 * - [map] ocupa la pantalla entera y se queda con los toques de la ventana libre: la lista solo responde desde su primer
 *   elemento (el recorte de la capa también recorta los toques).
 * - [header] y [controls] se quedan siempre a la vista (Álvaro, 2026-12-25); al deslizar solo se encoge el mapa.
 * - Con [MapTrayState.mapOnly] la lista desaparece y sale [miniBar].
 * - [card] es la tarjeta del punto tocado: sale sobre el mapa, sin tapar el punto, y la lista no se mueve (Álvaro, 2026-12-25).
 *
 * Todo se mide: con letra grande o en un móvil bajo cambian los altos y el reparto se recalcula.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapTrayScaffold(
    state: MapTrayState,
    /** Se está buscando: la bandeja se queda plegada y el mapa encuadra en la ventana pequeña. */
    folded: Boolean = false,
    /** Se está escribiendo, con el teclado puesto: la lista sube hasta los controles y los botones del mapa se quitan. */
    typing: Boolean = false,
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
    card: (@Composable () -> Unit)? = null,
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
                controls = state.controlsPx.toFloat(),
                window = window.toPx(), shrink = (window * 0.425f).toPx(), pill = 34.dp.toPx(), typing = typing
            )
        }
        androidx.compose.runtime.SideEffect { state.geometry = geometry }
        val progress = { geometry.progress(state.scrolled(geometry.travel)) }
        val controlsDp = with(density) { state.controlsPx.toDp() }
        val cardDp = if (card == null) 0.dp else with(density) { state.cardPx.toDp() }
        val cardTop = with(density) { geometry.cardTop(cardDp.toPx(), PinRoom.toPx(), (full - bottomInset - Floating.Gap).toPx()).toDp() }
        val insets = when {
            state.mapOnly -> MapInsets(controlsDp, bottomInset + MiniBarRoom + if (cardDp > 0.dp) cardDp + Floating.Gap else 0.dp)
            cardDp > 0.dp -> MapInsets(controlsDp, full - cardTop)
            folded -> with(density) { geometry.foldedInsets(full.toPx()).let { (top, bottom) -> MapInsets(top.toDp(), bottom.toDp()) } }
            else -> MapInsets(controlsDp, (full - controlsDp - window + 40.dp).coerceAtLeast(0.dp))
        }

        // El mapa es algo más alto que la pantalla: al plegar sube y no puede enseñar el borde.
        val extra = with(density) { (geometry.shrink / 2f).toDp() }
        Box(
            Modifier.fillMaxWidth().requiredHeight(full + extra * 2)
                .graphicsLayer { translationY = if (state.mapOnly || card != null) 0f else geometry.mapShift(progress()) }
        ) { map(MapInsets(insets.top + extra, insets.bottom + extra)) }

        AnimatedVisibility(!state.mapOnly, enter = fadeIn(), exit = fadeOut()) {
            TrayList(state, geometry, progress, isRefreshing, onRefresh, listModifier, bottomInset, content)
        }

        StatusBarShade()
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().onControlsMeasured(state).statusBarsPadding().padding(top = 6.dp)
            ) {
                Box(Modifier.padding(horizontal = Floating.Side).padding(bottom = Floating.Gap)) { header() }
                Column(Modifier.fillMaxWidth().padding(horizontal = Floating.Side), content = controls)
            }
            if (!typing) Box(Modifier.align(Alignment.End).padding(end = 10.dp, top = 6.dp)) {
                val collapsed by remember(state, geometry) {
                    androidx.compose.runtime.derivedStateOf { !state.mapOnly && progress() > 0.25f }
                }
                // Con la tarjeta de un punto tampoco caben los tres botones.
                mapControls(collapsed || (card != null && !state.mapOnly))
            }
        }
        if (card != null) Box(
            Modifier.padding(horizontal = Floating.Side)
                .then(
                    if (state.mapOnly) Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + MiniBarRoom + Floating.Gap)
                    else Modifier.offset(y = cardTop)
                )
                // Hasta medirla no se sabe dónde va.
                .graphicsLayer { alpha = if (state.cardPx > 0) 1f else 0f }
                .onSizeChanged { state.cardPx = it.height }
        ) { card() }
        val lift = LocalBubbleLift.current
        val room = if (!state.mapOnly) 0.dp else if (cardDp > 0.dp) MiniBarRoom + cardDp else 66.dp
        androidx.compose.runtime.DisposableEffect(room) {
            lift.value = room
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
                        val top = geometry.clipTop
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

/** Guarda el alto de los controles, que cambia con el tamaño de letra y con lo que se despliegue. */
private fun Modifier.onControlsMeasured(state: MapTrayState): Modifier =
    this.onSizeChanged { if (kotlin.math.abs(it.height - state.controlsPx) > 1) state.controlsPx = it.height }
