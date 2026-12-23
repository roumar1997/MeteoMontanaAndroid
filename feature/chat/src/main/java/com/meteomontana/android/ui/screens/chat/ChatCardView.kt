package com.meteomontana.android.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.chat.ChatCard
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.AerialPhoto
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.TopoFill
import com.meteomontana.android.ui.components.toTopoLines
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.formatDayMonth
import com.meteomontana.android.ui.share.shareBaseUrl
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.scoreColor

private val CARD_WIDTH = 210.dp
private val PHOTO_HEIGHT = 130.dp
private val BoardBlue = Brush.linearGradient(listOf(Color(0xFF2A2F4A), Color(0xFF14162A)))
internal val GymTerra = Brush.linearGradient(listOf(Color(0xFFC2410C), Color(0xFF7A2A0A)))

/** Lo que alguien ha mandado al chat, como tarjeta. Tocarla lo abre. [ink] es el color del texto de su burbuja. */
@Composable
fun ChatCardView(link: ChatLink, cards: ChatCardsViewModel, ink: Color, onOpen: (ChatLink) -> Unit) {
    val all by cards.cards.collectAsStateWithLifecycle()
    LaunchedEffect(link) { cards.want(link) }
    if (link !in all) {
        Box(Modifier.width(CARD_WIDTH).height(PHOTO_HEIGHT).clip(RoundedCornerShape(12.dp)).background(ink.copy(alpha = 0.09f)))
        return
    }
    when (val card = all[link]) {
        null -> LinkFallback(link, ink)
        is ChatCard.Line -> LineCard(card, ink) { onOpen(link) }
        is ChatCard.School -> CardFrame(PHOTO_HEIGHT, { AerialPhoto(card.lat, card.lon, Modifier.fillMaxSize()) }, { onOpen(link) }) {
            TitleRow(card.name, ink) { card.score?.let { ScoreTag(it) } }
            Small(card.dryRock?.let { stringResource(if (it) R.string.chat_today_dry else R.string.chat_today_wet) } ?: stringResource(R.string.chat_card_school), ink)
        }
        is ChatCard.Meetup -> MeetupCard(card.meetup, ink) { onOpen(link) }
        is ChatCard.Board -> CardFrame(84.dp, { BoardCover(card) }, onClick = null) {
            TitleRow(card.name, ink) { GradePill(card.grade) }
            Small(stringResource(R.string.chat_card_board), ink)
        }
    }
}

@Composable
private fun LineCard(card: ChatCard.Line, ink: Color, onClick: () -> Unit) = CardFrame(PHOTO_HEIGHT, {
    val photo = card.photo
    if (photo.isNullOrBlank()) CoverIcon(CumbreIcons.Mountain)
    else TopoFill(photo, remember(card) { listOf(card.line).toTopoLines() }, Modifier.fillMaxSize(), focusedIndex = 0, firstNumber = card.number)
}, onClick) {
    TitleRow(card.line.displayName, ink) { GradePill(card.line.grade, lineId = card.line.id) }
    Small(listOfNotNull(card.school.ifBlank { null }, card.sector).joinToString(" · "), ink)
}

@Composable
private fun MeetupCard(meetup: Meetup, ink: Color, onClick: () -> Unit) = CardFrame(84.dp, {
    val lat = meetup.schoolLat
    val lon = meetup.schoolLon
    if (!meetup.isGymMeetup && lat != null && lon != null) AerialPhoto(lat, lon, Modifier.fillMaxSize())
    else Box(Modifier.fillMaxSize().background(GymTerra))
    CoverIcon(CumbreIcons.Groups)
}, onClick) {
    TitleRow(meetup.name, ink) { }
    Small((listOfNotNull(meetup.placeName ?: meetup.schoolName) + meetup.days.take(2).map(::formatDayMonth)).joinToString(" · "), ink)
}

@Composable
private fun CardFrame(coverHeight: Dp, cover: @Composable BoxScope.() -> Unit, onClick: (() -> Unit)?, text: @Composable () -> Unit) = Column(
    Modifier.width(CARD_WIDTH).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(top = 3.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp)
) {
    Box(Modifier.fillMaxWidth().height(coverHeight).clip(RoundedCornerShape(12.dp)).background(Color(0xFF26241D)), content = cover)
    text()
}

@Composable
private fun TitleRow(title: String, ink: Color, trailing: @Composable () -> Unit) = Row(
    Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    Text(
        title, Modifier.weight(1f, fill = false), color = ink, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 18.sp,
        maxLines = 2, overflow = TextOverflow.Ellipsis
    )
    trailing()
}

@Composable
private fun Small(text: String, ink: Color) {
    if (text.isNotEmpty()) Text(text, color = ink.copy(alpha = 0.75f), fontFamily = Sans, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun ScoreTag(score: Int) = Text(
    "$score", Modifier.clip(RoundedCornerShape(8.dp)).background(scoreColor(score)).padding(horizontal = 8.dp, vertical = 2.dp),
    color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1
)

@Composable
private fun BoxScope.CoverIcon(icon: ImageVector) = Icon(
    icon, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.Center).size(34.dp)
)

@Composable
private fun BoxScope.BoardCover(card: ChatCard.Board) {
    Box(Modifier.fillMaxSize().background(BoardBlue))
    Icon(CumbreIcons.Grid, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(56.dp))
    Text(
        listOfNotNull(boardName(card.board), card.angle?.let { "$it°" }).joinToString(" · "),
        Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp),
        color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1
    )
}

internal fun boardName(wire: String): String = wire.lowercase().replaceFirstChar { it.uppercase() }

/** Ya no existe o no se ha podido cargar: su enlace de siempre. */
@Composable
private fun LinkFallback(link: ChatLink, ink: Color) {
    val opener = LocalUriHandler.current
    val url = link.url(shareBaseUrl())
    Row(
        Modifier.width(CARD_WIDTH).clickable { runCatching { opener.openUri(url) } }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(CumbreIcons.Link, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.chat_card_open_link), color = ink, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}
