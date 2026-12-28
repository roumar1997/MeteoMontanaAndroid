package com.meteomontana.android.ui.screens.notifications

import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.screens.profile.MenuChevron
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.domain.usecase.notifications.NotificationTarget
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Image
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Notification
import com.meteomontana.android.domain.model.NotificationPhrases
import com.meteomontana.android.domain.usecase.notifications.NotificationGroup

// Color del iconito de la esquina según el tipo.
private val CornerBlue = Color(0xFF3B7DD8)
private val CornerRed = Color(0xFFD64545)
private val CornerGreen = Color(0xFF4F7A3A)
private val CornerGold = Color(0xFFC9A24A)

private fun cornerIcon(type: String): Pair<ImageVector, Color> = when (type) {
    "NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_ACCEPTED" -> CumbreIcons.PersonAdd to CornerBlue
    "FEED_LIKE", "FEED_COMMENT_LIKE" -> Icons.Filled.Favorite to CornerRed
    "FEED_COMMENT" -> CumbreIcons.Bubble to CornerGreen
    "FEED_MENTION" -> Icons.Filled.AlternateEmail to CornerGreen
    "MEETUP_NEW", "MEETUP_JOINED" -> CumbreIcons.Groups to CornerGold
    else -> CumbreIcons.Bell to CornerGold
}

/** «**usuario** acción · hace X». Los avisos antiguos (sin actor) siguen con título y cuerpo. */
@Composable
internal fun notificationText(g: NotificationGroup): AnnotatedString {
    val n = g.lead
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    val muted = SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val age = notificationDateLabel(n.createdAt)
    val who = n.actorName
    val subject = n.subject?.takeIf { it.isNotBlank() }
    val many = g.others > 0
    return buildAnnotatedString {
        if (NotificationPhrases.fromTeam(n.type) || who == null) {
            withStyle(bold) { append(n.title) }
            n.body?.takeIf { it.isNotBlank() }?.let { append(" · "); append(it) }
        } else {
            withStyle(bold) { append(who) }
            if (many) {
                append(" ${stringResource(R.string.notif_and)} ")
                withStyle(bold) { append(stringResource(R.string.notif_n_more, g.others)) }
            }
            append(" ")
            val phrased = NotificationPhrases.action(n.type, many, n.postPhrase, com.meteomontana.android.util.AppText.lang())
            append(
                if (phrased != null) phrased else when (n.type) {
                    "NEW_FOLLOWER" -> stringResource(R.string.notif_act_follow)
                    "FOLLOW_REQUEST" -> stringResource(R.string.notif_act_request)
                    "FOLLOW_ACCEPTED" -> stringResource(R.string.notif_act_accepted)
                    "FEED_LIKE" -> when {
                        many && subject != null -> stringResource(R.string.notif_act_like_many_of, subject)
                        many -> stringResource(R.string.notif_act_like_many)
                        subject != null -> stringResource(R.string.notif_act_like_of, subject)
                        else -> stringResource(R.string.notif_act_like)
                    }
                    "FEED_COMMENT" ->
                        if (subject != null) stringResource(R.string.notif_act_comment_of, subject)
                        else stringResource(R.string.notif_act_comment)
                    "FEED_COMMENT_LIKE" ->
                        if (many) stringResource(R.string.notif_act_comment_like_many)
                        else stringResource(R.string.notif_act_comment_like)
                    "FEED_MENTION" -> stringResource(R.string.notif_act_mention)
                    "MEETUP_NEW" ->
                        if (subject != null) stringResource(R.string.notif_act_meetup_of, subject)
                        else stringResource(R.string.notif_act_meetup)
                    else -> n.body.orEmpty()
                }
            )
        }
        withStyle(muted) { append(" · $age") }
    }
}

/** Quién, qué ha hecho y cuándo; con un punto si aún no se ha leído. [follow] es el botón de seguir, si toca. */
@Composable
internal fun NotificationRow(g: NotificationGroup, onClick: () -> Unit, follow: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().background(floatingCardColor()).clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    NotificationAvatar(g.lead)
    Text(
        notificationText(g), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, maxLines = 5, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 19.sp)
    )
    follow()
    NotificationEnd(g.lead)
    if (g.unread) UnreadDot()
}

@Composable
private fun UnreadDot() {
    val unread = stringResource(R.string.notif_unread)
    Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).semantics { contentDescription = unread })
}

/** La foto de quien provoca el aviso (o el logo, si es del equipo) con el tipo de aviso en la esquina. */
@Composable
private fun NotificationAvatar(n: Notification) = Box(Modifier.size(48.dp)) {
    if (NotificationPhrases.fromTeam(n.type)) {
        Image(painterResource(com.meteomontana.android.core.designsystem.R.drawable.logo_cumbre), null, Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape))
        return@Box
    }
    Box(Modifier.align(Alignment.CenterStart)) { PersonAvatar(n.actorPhotoUrl, n.actorName ?: n.title, n.actorUid, 44.dp) }
    val (icon, tint) = cornerIcon(n.type)
    Box(
        Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(tint).border(2.dp, floatingCardColor(), CircleShape),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(11.dp)) }
}

/** La miniatura de lo que ha gustado o comentado; si no hay, una flecha en los avisos que llevan a algún sitio. */
@Composable
private fun NotificationEnd(n: Notification) = when {
    n.type == "NEW_FOLLOWER" -> Unit
    n.thumbUrl != null -> AsyncImage(n.thumbUrl, null, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
    NotificationTarget.of(n) != null -> MenuChevron()
    else -> Unit
}
