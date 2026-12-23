package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.domain.model.FeatureKey
import com.meteomontana.android.ui.components.FeatureOffNotice
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.screens.detail.guide.sectorTitle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meteomontana.android.R
import com.meteomontana.android.ui.screens.detail.guide.GuideOverview
import com.meteomontana.android.ui.theme.Mono
import kotlin.math.roundToInt

/** Al pie de la guía: el mapa de los sectores en grande y la guía en PDF. */
@Composable
internal fun GuideExtras(state: SchoolBlocksViewModel.UiState, vm: SchoolBlocksViewModel, schoolName: String) {
    var mapOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.fl_guide_paper), style = rowTitle(16))
        if (state.overview != null) SheetAction(Icons.Outlined.Map, stringResource(R.string.fl_school_map), { mapOpen = true })
        PdfRow(state, vm, schoolName)
    }
    if (mapOpen) state.overview?.let { overview ->
        OverviewFullScreen(overview, onDismiss = { mapOpen = false }) { name -> mapOpen = false; vm.openSectorNamed(name) }
    }
}

/** «Descargar guía en PDF»: toda la escuela o solo un sector. El servidor puede ponerlo en pausa (`guide_pdf`). */
@Composable
private fun PdfRow(state: SchoolBlocksViewModel.UiState, vm: SchoolBlocksViewModel, schoolName: String) {
    var choosing by remember { mutableStateOf(false) }
    val guide = state.guideView
    val flags = LocalFeatureFlags.current
    val on = flags.isEnabled(FeatureKey.GUIDE_PDF)
    Box(Modifier.alpha(if (on) 1f else 0.5f)) {
        SheetAction(
            Icons.Outlined.PictureAsPdf, stringResource(if (state.makingPdf) R.string.sguide_making_pdf else R.string.sguide_download_pdf),
            onClick = {
                if (!on || state.makingPdf || guide == null) return@SheetAction
                if (guide.sectors.size > 1) choosing = true else vm.exportPdf(schoolName, null)
            }
        )
    }
    if (!on) FeatureOffNotice(flags.messageFor(FeatureKey.GUIDE_PDF))
    if (choosing && guide != null) FloatingSheet(stringResource(R.string.sguide_download_pdf), { choosing = false }) {
        SheetAction(Icons.Outlined.MenuBook, stringResource(R.string.sguide_whole_school), { choosing = false; vm.exportPdf(schoolName, null) })
        SheetNote(stringResource(R.string.sguide_one_sector))
        guide.sectors.forEach { sector ->
            SheetAction(
                Icons.Outlined.PictureAsPdf, sectorTitle(sector), { choosing = false; vm.exportPdf(schoolName, sector.key) },
                detail = pluralStringResource(R.plurals.fl_lines, sector.lineCount, sector.lineCount)
            )
        }
    }
}

/** La imagen del mapa con los sectores encima como botones (en la tarjeta y a pantalla completa). */
@Composable
private fun OverviewCanvas(ov: GuideOverview, labelScale: Float, onSector: (String) -> Unit) {
    val img = remember(ov.image) { ov.image.asImageBitmap() }
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(ov.image.width.toFloat() / ov.image.height.coerceAtLeast(1))) {
        Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        ov.sectors.forEach { s ->
            var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            Text(
                s.name.uppercase(),
                fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = (8.5f * labelScale).sp, letterSpacing = 0.4.sp,
                color = Color(0xFF1C1C1A), maxLines = 1,
                modifier = Modifier
                    .offset { IntOffset((s.x * wPx - size.width / 2).roundToInt(), (s.y * hPx - size.height / 2).roundToInt()) }
                    .onSizeChanged { size = it }
                    .clip(CircleShape).background(Color.White.copy(alpha = 0.85f))
                    .clickable { onSector(s.name) }
                    .padding(horizontal = (5 * labelScale).dp, vertical = (2.5f * labelScale).dp)
            )
        }
    }
}

/** El mapa general a pantalla completa: pellizcar para acercar, arrastrar, tocar un sector para ir a él. */
@Composable
private fun OverviewFullScreen(ov: GuideOverview, onDismiss: () -> Unit, onSector: (String) -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableStateOf(1f) }
        var dx by remember { mutableStateOf(0f) }
        var dy by remember { mutableStateOf(0f) }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            if (scale > 1f) { dx += pan.x; dy += pan.y } else { dx = 0f; dy = 0f }
                        }
                    }
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = dx, translationY = dy),
                contentAlignment = Alignment.Center
            ) { OverviewCanvas(ov, labelScale = 1f / scale, onSector = onSector) }
            Column(Modifier.align(Alignment.TopEnd).padding(16.dp), horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Close, stringResource(com.meteomontana.android.core.ui.R.string.common_close),
                    Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                        .clickable(onClick = onDismiss).padding(8.dp), tint = Color.White)
                Text(stringResource(R.string.sguide_tap_sector), color = Color.White, fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
    }
}

