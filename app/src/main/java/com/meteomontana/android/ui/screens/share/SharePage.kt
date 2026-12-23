package com.meteomontana.android.ui.screens.share

import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.DialogSystemBars
import com.meteomontana.android.ui.screens.detail.BackIcon
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor
import kotlinx.coroutines.launch

/** Tamaño de la imagen: historia (9:16) o publicación (4:5). Se dibuja en unidades de 360 de ancho y sale a 1080 px. */
internal enum class ShareFormat(val height: Int) { STORY(640), POST(450) }

internal const val SHARE_WIDTH = 360
private const val SHARE_DENSITY = 3f

/** Fotos y trozos de mapa que faltan por llegar: hasta entonces no se comparte, que saldrían huecos. */
@Stable
internal class ShareLoads {
    private val pending = mutableStateMapOf<Any, Unit>()
    val ready: Boolean get() = pending.isEmpty()
    fun start(key: Any) { pending[key] = Unit }
    fun end(key: Any) { pending.remove(key) }
}

internal val LocalShareLoads = staticCompositionLocalOf { ShareLoads() }

/** Imagen dentro de lo que se comparte: avisa de cuándo está y se carga en memoria normal, que si no, no se puede copiar. */
@Composable
internal fun ShareImage(
    url: String, modifier: Modifier = Modifier, contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Crop,
    alignment: Alignment = Alignment.Center, maxSide: Int? = null, onSize: (Float, Float) -> Unit = { _, _ -> }
) {
    val loads = LocalShareLoads.current
    val key = remember(url) { Any() }
    // Una imagen ya descargada llega antes que el efecto: por eso se apunta «falta» solo si de verdad falta.
    var done by remember(url) { mutableStateOf(false) }
    DisposableEffect(key, done) {
        if (!done) loads.start(key)
        onDispose { loads.end(key) }
    }
    val side = maxSide ?: 1600
    AsyncImage(
        // Tamaño exacto y con su propia clave: si no, Coil devuelve la copia grande que ya tiene y el desenfoque no sale.
        ImageRequest.Builder(LocalContext.current).data(url).allowHardware(false).size(side).precision(Precision.EXACT).memoryCacheKey("$url#$side").build(), contentDescription = null,
        modifier = modifier, contentScale = contentScale, alignment = alignment, filterQuality = FilterQuality.Medium,
        onState = { state ->
            if (state is AsyncImagePainter.State.Success) state.result.drawable.let { onSize(it.intrinsicWidth.toFloat(), it.intrinsicHeight.toFloat()) }
            if (state is AsyncImagePainter.State.Success || state is AsyncImagePainter.State.Error) done = true
        }
    )
}

/** Pantalla de compartir: la imagen tal como va a salir, lo que se puede cambiar ([options]) y a dónde mandarla. */
@Composable
internal fun SharePage(format: ShareFormat, content: ShareText, onDismiss: () -> Unit, options: @Composable ColumnScope.() -> Unit, card: @Composable () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars()
        val layer = rememberGraphicsLayer()
        val loads = remember { ShareLoads() }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BackIcon(onDismiss)
                Text(stringResource(R.string.fl_share_title), color = MaterialTheme.colorScheme.onBackground, style = rowTitle(20))
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompositionLocalProvider(LocalShareLoads provides loads) { SharePreview(format, layer, card) }
                Spacer(Modifier.height(2.dp))
                options()
                ShareTargets(loads.ready, layer, content)
            }
        }
    }
}

/** La tarjeta se compone a su tamaño real y se encoge para enseñarla: lo que se ve es exactamente lo que se manda. */
@Composable
private fun SharePreview(format: ShareFormat, layer: GraphicsLayer, card: @Composable () -> Unit) {
    val width = SHARE_WIDTH * SHARE_DENSITY
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val shown = minOf(maxWidth * if (format == ShareFormat.STORY) 0.72f else 0.8f, 340.dp)
        val scale = with(LocalDensity.current) { shown.toPx() } / width
        Box(Modifier.size(shown, shown * format.height / SHARE_WIDTH).shadow(8.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))) {
            CompositionLocalProvider(LocalDensity provides Density(SHARE_DENSITY, 1f)) {
                Box(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                        .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                        .requiredSize(SHARE_WIDTH.dp, format.height.dp).background(Color(0xFF26241D)).clipToBounds()
                ) { card() }
            }
        }
    }
}

/** Una fila de opciones centrada; baja de línea si no cabe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ShareChoices(options: List<Pair<T, String>>, selected: T, icon: ((T) -> ImageVector)? = null, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) -> ShareChip(label, value == selected, icon?.invoke(value)) { onPick(value) } }
    }
}

@Composable
internal fun ShareChip(label: String, on: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val fg = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.clip(CircleShape).background(if (on) terraFillColor() else MaterialTheme.colorScheme.surface)
            .selectable(selected = on, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 38.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = fg)
        Text(label, color = fg, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, platformStyle = NoFontPadding))
    }
}

@Composable
private fun ShareTargets(ready: Boolean, layer: GraphicsLayer, content: ShareText) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(
            Triple(ShareTarget.INSTAGRAM, Icons.Outlined.AutoAwesomeMotion, "Instagram"), Triple(ShareTarget.WHATSAPP, Icons.AutoMirrored.Outlined.Chat, "WhatsApp"),
            Triple(ShareTarget.COPY, Icons.Outlined.Link, stringResource(R.string.fl_copy_link)), Triple(ShareTarget.SAVE, Icons.Outlined.FileDownload, stringResource(R.string.fl_share_save)),
            Triple(ShareTarget.MORE, Icons.Outlined.MoreHoriz, stringResource(R.string.fl_share_more))
        ).forEach { (target, icon, label) ->
            val enabled = !busy && (ready || target == ShareTarget.COPY)
            Column(
                Modifier.weight(1f).alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button) {
                    busy = true
                    scope.launch { try { shareTo(context, target, layer, content) } finally { busy = false } }
                }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text(label, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
            }
        }
    }
}
