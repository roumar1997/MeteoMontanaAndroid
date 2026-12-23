package com.meteomontana.android.ui.screens.share

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.parseLineStroke
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.screens.detail.stone.StoneFace
import com.meteomontana.android.ui.screens.detail.stone.StoneLine
import com.meteomontana.android.ui.screens.schools.explore.stoneName
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.AppText

/** Quién la ha hecho, si se quiere poner. */
internal data class SharePerson(val name: String, val photo: String?, val uid: String)

/** Todo lo que sale en la imagen de una piedra. [line] null = la piedra entera; [face] null = todas sus fotos. */
internal data class StoneShot(
    val block: Block, val faces: List<StoneFace>, val school: String, val sector: String?, val score: Int?,
    val line: StoneLine?, val face: Int?, val person: SharePerson?
) {
    /** Las fotos que salen: la de la línea, la elegida o todas (hasta seis). */
    val shown: List<StoneFace> = when {
        line != null -> faces.filter { f -> f.lines.any { it.line.id == line.line.id } }
        face != null -> listOfNotNull(faces.filter { it.photo != null }.getOrNull(face))
        else -> faces
    }.filter { it.photo != null }.take(MAX_PHOTOS)

    val list: List<StoneLine> = if (line != null) emptyList() else if (face != null && shown.isNotEmpty()) shown.flatMap { it.lines } else faces.flatMap { it.lines }

    private companion object { const val MAX_PHOTOS = 6 }
}

private val W = SHARE_WIDTH.dp

/** Con mapa: la foto enmarcada sobre el satélite, y el punto donde está. */
@Composable
internal fun MapStoneCard(shot: StoneShot, format: ShareFormat) {
    val story = format == ShareFormat.STORY
    val h = format.height.dp
    if (shot.shown.isEmpty()) {
        ShareMap(shot.block.lat, shot.block.lon, W, h, DpOffset(W / 2, h / 2))
        Shade(0.75f, 0.1f, 0.85f)
        SharePin(Modifier.offset(W / 2 - 20.dp, h / 2 - 20.dp))
        ShotTitle(shot, format, Modifier.padding(horizontal = 18.dp, vertical = 22.dp))
        Foot(shot)
        return
    }
    val single = shot.shown.size == 1
    var ratio by remember(shot.shown) { mutableFloatStateOf(if (single) 0.75f else 1f) }
    val top = (if (story) (if (shot.person != null) 164 else 128) else if (shot.person != null) 100 else 62).dp
    val rows = shot.list.take(MAX_LINES).size.let { if (it == 0) 0 else if (it > TWO_COLUMNS) (it + 1) / 2 else it }
    val listHeight = if (rows == 0) 0.dp else (rows * 24 + 14).dp
    val room = h - top - (if (!story) 72 else if (single && ratio < 1f) 140 else 170).dp - listHeight
    val widest = if (shot.list.isEmpty() && ratio < 1f) 300.dp else 324.dp
    val photoWidth = minOf(widest, room * ratio)
    val photoHeight = if (single) photoWidth / ratio else minOf(room, 300.dp)
    val cardWidth = if (shot.list.isEmpty()) photoWidth else maxOf(photoWidth, 300.dp)
    val bottom = top + photoHeight + listHeight + 10.dp
    val pin = if (story) bottom + maxOf(34.dp, (560.dp - bottom) / 2) else top + photoHeight / 2
    ShareMap(shot.block.lat, shot.block.lon, W, h, DpOffset(W / 2, pin))
    Shade(0.72f, 0.12f, 0.8f)
    if (story) SharePin(Modifier.offset(W / 2 - 20.dp, pin - 20.dp))
    ShotTitle(shot, format, Modifier.padding(start = 18.dp, end = 18.dp, top = if (story) 22.dp else 12.dp), compact = !story)
    Column(Modifier.offset((W - cardWidth) / 2 - 5.dp, top).width(cardWidth + 10.dp).background(Color.White, RoundedCornerShape(20.dp)).padding(5.dp)) {
        Box(Modifier.size(cardWidth, photoHeight).clip(RoundedCornerShape(16.dp))) { ShotPhotos(shot) { if (single) ratio = it.coerceIn(0.5f, 2f) } }
        ShotLines(shot, dark = false, max = MAX_LINES)
    }
    Foot(shot)
    ShareMapCredit(Modifier.fillMaxWidth().wrapContentWidth(Alignment.End))
}

/** A toda foto: la foto ocupa la imagen entera y el mapa va en un círculo, en el lado que la línea deja libre. */
@Composable
internal fun PhotoStoneCard(shot: StoneShot, format: ShareFormat) {
    val story = format == ShareFormat.STORY
    val h = format.height.dp
    val whole = shot.line == null
    if (shot.shown.isEmpty()) { MapStoneCard(shot, format); return }
    val clear = if (whole && story) 225.dp else if (story) 150.dp else 120.dp
    if (whole) {
        ShareMap(shot.block.lat, shot.block.lon, W, h, DpOffset(W / 2, h - 90.dp))
        Box(Modifier.fillMaxSize().background(Color(0xA6141412)))
        Box(Modifier.size(W, h - if (story) clear else 150.dp)) { ShotPhotos(shot) }
    } else Box(Modifier.fillMaxSize()) { ShotPhotos(shot, clear) }
    Shade(0.12f, 0f, 0.92f)
    if (story && !whole) {
        val tip = shot.line?.let { parseLineStroke(it.line.linePath).points.minByOrNull { p -> p.y } }
        Box(Modifier.fillMaxWidth().padding(16.dp, 24.dp), contentAlignment = if ((tip?.x ?: 0f) > 0.5f) Alignment.TopStart else Alignment.TopEnd) {
            Box(Modifier.size(86.dp).clip(CircleShape).background(Color.White).padding(3.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                ShareMap(shot.block.lat, shot.block.lon, 80.dp, 80.dp, DpOffset(40.dp, 40.dp), zoom = 16)
                SharePin(small = true)
                ShareMapCredit(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 68.dp), verticalArrangement = Arrangement.Bottom) {
        ShotTitle(shot, format)
        ShotLines(shot, dark = true, max = if (story) MAX_LINES else 4)
    }
    Foot(shot)
    if (whole) ShareMapCredit(Modifier.fillMaxSize().wrapContentSize(Alignment.BottomEnd))
}

/** La de siempre: la foto entera con sus números y salidas sobre ella misma desenfocada. */
@Composable
internal fun ClassicStoneCard(shot: StoneShot, format: ShareFormat) {
    val story = format == ShareFormat.STORY
    shot.shown.firstOrNull()?.photo?.let { BlurredPhoto(it) }
    Box(Modifier.fillMaxSize().background(Color(0x59141412)))
    Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = if (story) 34.dp else 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShotTitle(shot, format, withSector = true)
        if (shot.shown.isEmpty()) Spacer(Modifier.weight(1f))
        else Box(Modifier.weight(1f).fillMaxWidth()) { ShotPhotos(shot, whole = true) }
        if (story) ShotLines(shot, dark = true, max = MAX_LINES)
        if (story && shot.line != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(108.dp, 86.dp).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(2.dp).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                ShareMap(shot.block.lat, shot.block.lon, 104.dp, 82.dp, DpOffset(52.dp, 41.dp), zoom = 16)
                SharePin(small = true)
                ShareMapCredit(Modifier.align(Alignment.BottomEnd))
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(shot.school, color = Color.White, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp))
                shot.sector?.let { Text(stringResource(R.string.fl_share_sector, it), color = Color.White, style = TextStyle(fontFamily = Sans, fontSize = 13.sp)) }
                shot.score?.let {
                    Text(
                        stringResource(R.string.fl_share_today_score, it), Modifier.clip(RoundedCornerShape(8.dp)).background(scoreColor(it)).padding(horizontal = 9.dp, vertical = 3.dp),
                        color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    )
                }
            }
        }
        ShareFooter("Cumbre", if (shot.line != null) stringResource(R.string.fl_share_open_link) else "${shot.school} · ${stringResource(R.string.fl_share_open_link)}", null)
    }
}

private const val MAX_LINES = 8
private const val TWO_COLUMNS = 4

/** Oscurece arriba, en medio y abajo para que el texto blanco se lea siempre. */
@Composable
private fun Shade(top: Float, middle: Float, bottom: Float) {
    val dark = Color(0xFF141412)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to dark.copy(alpha = top), 0.4f to dark.copy(alpha = middle), 0.6f to dark.copy(alpha = middle), 1f to dark.copy(alpha = bottom))))
}

@Composable
private fun Foot(shot: StoneShot) = Box(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 14.dp), contentAlignment = Alignment.BottomStart) {
    ShareFooter(shot.school, shot.sector?.let { stringResource(R.string.fl_share_sector, it) } ?: "Cumbre", shot.score)
}

/** El grado y el nombre de la línea (o el de la piedra), y debajo de qué piedra es. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShotTitle(shot: StoneShot, format: ShareFormat, modifier: Modifier = Modifier, compact: Boolean = false, withSector: Boolean = false) {
    val line = shot.line?.line
    val stone = stoneName(shot.block.name)
    val name = if (line == null) stone else line.name.ifBlank { stringResource(R.string.fl_unnamed) }
    val size = if (name.length > 22) 25 else if (name.length > 15) 30 else if (format == ShareFormat.POST) 32 else 38
    val detail = listOfNotNull(
        if (line == null) AppText.lineCount(shot.list.size, shot.block.discipline) else stone, line?.let { startTypeLabel(it.startType) }?.lowercase(), shot.sector?.takeIf { withSector }
    ).joinToString(" · ")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        shot.person?.let { p ->
            Row(Modifier.padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(34.dp).background(Color.White, CircleShape).padding(2.dp).clip(CircleShape)) {
                    if (p.photo != null) ShareImage(p.photo, Modifier.fillMaxSize(), maxSide = 200) else PersonAvatar(null, p.name, p.uid, 30.dp)
                }
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p.name) }
                        append(" " + stringResource(R.string.fl_share_sent_it))
                    }, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontSize = 14.sp)
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            ShareGrade(line?.grade, 19)
            Text(name, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.1f).sp))
        }
        if (!compact) Text(detail, color = Color.White.copy(alpha = 0.92f), style = TextStyle(fontFamily = Sans, fontSize = 15.sp))
    }
}

/** Una foto llena el hueco; varias se reparten de dos en dos, y si son impares la última va a lo ancho. */
@Composable
private fun ShotPhotos(shot: StoneShot, clear: Dp = 0.dp, whole: Boolean = false, onRatio: (Float) -> Unit = {}) {
    val focus = shot.line?.line?.id
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        shot.shown.chunked(2).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { face -> ShareTopo(face.photo!!, face.lines, focus, Modifier.weight(1f).fillMaxHeight(), clear, whole, onRatio) }
            }
        }
    }
}

/** Qué líneas tiene la piedra, con el número que llevan en la foto. */
@Composable
private fun ShotLines(shot: StoneShot, dark: Boolean, max: Int) {
    if (shot.list.isEmpty()) return
    val lines = shot.list.take(max)
    val ink = if (dark) Color.White else Color(0xFF1C1C1A)
    Column(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 2.dp)) {
        lines.chunked(if (lines.size > TWO_COLUMNS) 2 else 1).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { item ->
                    Row(Modifier.weight(1f).height(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val easy = lineColor(item.line.grade) == com.meteomontana.android.ui.screens.detail.EasyGrade
                        Box(Modifier.size(17.dp).background(lineColor(item.line.grade), CircleShape), contentAlignment = Alignment.Center) {
                            Text("${item.number}", color = if (easy) Color(0xFF1C1C1A) else Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 10.sp, platformStyle = NoFontPadding))
                        }
                        Text(
                            item.line.name.ifBlank { stringResource(R.string.fl_unnamed) }, Modifier.weight(1f), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        )
                        ShareGrade(item.line.grade, 10)
                    }
                }
                if (row.size == 1 && lines.size > TWO_COLUMNS) Spacer(Modifier.weight(1f))
            }
        }
        val more = shot.list.size - lines.size
        if (more > 0) Text(stringResource(R.string.fl_share_more_lines, more), color = ink.copy(alpha = 0.8f), style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
    }
}
