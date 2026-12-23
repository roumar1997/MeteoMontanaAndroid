package com.meteomontana.android.ui.screens.detail.guide

import com.meteomontana.android.ui.components.TopoFill
import com.meteomontana.android.ui.components.photoFrameRatio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.usecase.schools.GuideBlock
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.ui.components.CarouselPhoto
import com.meteomontana.android.ui.components.CommunityBadgesRow
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.PhotoCarousel
import com.meteomontana.android.ui.components.RestrictionMarkButton
import com.meteomontana.android.ui.components.TopoLine
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.parseLineStroke
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.screens.detail.Center
import com.meteomontana.android.ui.screens.detail.EasyGrade
import com.meteomontana.android.ui.screens.detail.GradePill
import com.meteomontana.android.ui.screens.schools.explore.Muted
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.screens.schools.explore.stoneName
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans

/** Una piedra de la guía: sus fotos con las líneas pintadas y debajo una fila por línea, con el mismo número que en la foto. */
@Composable
internal fun StoneCard(stone: GuideBlock, grade: String?, ticks: GuideTicks, actions: GuideActions) {
    val faces = remember(stone) { stone.faces }
    val lines = remember(faces) { faces.flatMap { it.lines } }
    val open = { actions.onOpen(lines.firstOrNull()?.lineId, stone.blockId) }
    Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = open).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stoneName(stone.blockName), Modifier.weight(1f), style = rowTitle(16))
            LocalSchoolRestrictions.current?.let { RestrictionMarkButton(it.forBlockId(stone.blockId)) }
            Text(stringResource(R.string.fl_open), color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        StonePhotos(faces, stoneName(stone.blockName)) { face -> actions.onOpen(face.lines.firstOrNull()?.lineId, stone.blockId) }
        lines.forEachIndexed { i, h ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            StoneLineRow(h, i + 1, ticks, dimmed = grade != null && (h.grade ?: "?") != grade) { actions.onOpen(h.lineId, h.blockId) }
        }
    }
}

@Composable
private fun StonePhotos(faces: List<GuideFace>, name: String, onOpen: (GuideFace) -> Unit) {
    val shown = faces.filter { it.photo != null }
    if (shown.isEmpty()) return
    val label = stringResource(R.string.fl_photo_of, name)
    val photos = remember(shown) {
        var next = 1
        faces.map { f -> CarouselPhoto(f.photo, next, f.lines.size).also { next += f.lines.size } }.filter { it.url != null }
    }
    var ratio by remember(shown) { mutableStateOf<Float?>(null) }
    PhotoCarousel(photos, rememberPagerState { photos.size }, Modifier.padding(bottom = 4.dp)) { i ->
        val face = shown[i]
        val lines = remember(face.id) { face.lines.map { h -> TopoLine(null, h.grade, h.startType, parseLineStroke(h.linePath).points) } }
        TopoFill(
            face.photo!!, lines,
            Modifier.fillMaxWidth().aspectRatio(photoFrameRatio(ratio)).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = label) { onOpen(face) },
            firstNumber = photos[i].firstNumber, onRatio = { if (i == 0) ratio = it }
        )
    }
}

@Composable
private fun StoneLineRow(h: LineSearchHit, number: Int, ticks: GuideTicks, dimmed: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (dimmed) 0.35f else 1f).clickable(onClick = onOpen).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        LineNumber(number, h.grade)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                h.lineName ?: stoneName(h.blockName), color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            )
            val stars = h.rating?.takeIf { (h.ratingCount ?: 0) > 0 }?.let { "★ %.1f".format(it) }
            val facts = listOfNotNull(startTypeLabel(h.startType), stars).joinToString(" · ")
            if (facts.isNotEmpty()) Muted(facts)
            CommunityBadgesRow(h)
            h.lineDescription?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Sans, fontStyle = FontStyle.Italic, fontSize = 12.5.sp))
            }
        }
        GradePill(h.grade, lineId = h.lineId)
        TickButton(h, ticks)
    }
}

/** El número de la línea en la foto, con el color de su grado. */
@Composable
internal fun LineNumber(number: Int, grade: String?, modifier: Modifier = Modifier) {
    val (argb, _, easy) = gradeArgb(grade)
    Box(modifier.size(24.dp).clip(CircleShape).background(if (easy) EasyGrade else Color(argb.toInt())), contentAlignment = Alignment.Center) {
        Text("$number", color = if (easy) Color(0xFF1C1C1A) else Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, platformStyle = NoFontPadding))
    }
}
