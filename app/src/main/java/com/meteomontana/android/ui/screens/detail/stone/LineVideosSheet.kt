package com.meteomontana.android.ui.screens.detail.stone

import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.BetaLink
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.ReportDialog
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** De qué línea son los vídeos (o de la piedra entera, si [line] es null) y su foto para las portadas. */
internal data class VideosOf(val line: BlockLine?, val title: String, val photo: String?)

/** Los vídeos de una línea en portadas, con la altura para la que sirven, y el hueco para poner otro. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LineVideosSheet(of: VideosOf, links: List<BetaLink>, myUid: String?, vm: BetaLinksViewModel, moderation: ModerationViewModel, onAdd: () -> Unit, onDismiss: () -> Unit) {
    var height by remember { mutableStateOf<String?>(null) }
    var reporting by remember { mutableStateOf<BetaLink?>(null) }
    val shown = links.filter { height == null || it.heightCategory == height }
    FloatingSheet(stringResource(R.string.fl_videos_of, of.title), onDismiss) {
        if (links.isEmpty()) SheetNote(stringResource(R.string.fl_no_videos))
        if (links.size > 1) Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(null to stringResource(R.string.fl_all_videos), "TALL" to "+1,70", "SHORT" to "−1,70").forEach { (key, label) -> ChoicePill(label, height == key, { height = key }) }
        }
        if (links.isNotEmpty() && shown.isEmpty()) SheetNote(stringResource(R.string.fl_no_videos_height))
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            val width = (maxWidth - 20.dp) / 3
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 3) {
                shown.forEach { link -> VideoTile(link, of, width, mine = link.uid == myUid, onDelete = { vm.delete(link.id) }, onReport = { reporting = link }) }
                AddTile(width, onAdd)
            }
        }
    }
    reporting?.let { l ->
        ReportDialog(
            title = stringResource(R.string.beta_report_title), authorLabel = null,
            onReport = { reason, _, details -> moderation.report("BETA_LINK", l.id, reason, details = details) }, onDismiss = { reporting = null }
        )
    }
}

@Composable
private fun VideoTile(link: BetaLink, of: VideosOf, width: Dp, mine: Boolean, onDelete: () -> Unit, onReport: () -> Unit) {
    val uri = LocalUriHandler.current
    val platform = VideoPlatform.of(link.url)
    val name = link.authorName?.takeIf { it.isNotBlank() } ?: platform.label()
    Column(Modifier.width(width)) {
        Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = stringResource(R.string.fl_play_video)) { runCatching { uri.openUri(link.url) } }) {
            LineCover(of, width, width * 4 / 3)
            PlatformBadge(platform, Modifier.padding(6.dp), 24.dp)
            Box(Modifier.align(Alignment.Center).size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(24.dp), tint = Color.White)
            }
            HeightTag(link.heightCategory, Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp))
            Icon(
                if (mine) Icons.Outlined.DeleteOutline else Icons.Outlined.Flag, stringResource(if (mine) R.string.common_delete else R.string.common_report),
                Modifier.clip(CircleShape).clickable(onClick = if (mine) onDelete else onReport).padding(9.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AddTile(width: Dp, onClick: () -> Unit) {
    val rule = MaterialTheme.colorScheme.outline
    Column(Modifier.width(width).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)) {
        Box(
            Modifier.size(width, width * 4 / 3).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).drawBehind {
                drawRoundRect(rule, cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }, contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.primary) }
        Text(stringResource(R.string.fl_add_video), Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp))
    }
}

/** La portada de un vídeo: la foto de la piedra recortada sobre su línea. */
@Composable
internal fun LineCover(of: VideosOf, width: Dp, height: Dp) {
    Box(Modifier.size(width, height).clipToBounds(), contentAlignment = Alignment.Center) {
        LineThumb(of.photo, of.line?.linePath, of.line?.grade, Modifier.requiredSize(height), side = height)
    }
}

/** De dónde es un vídeo, por su dirección. */
internal enum class VideoPlatform {
    INSTAGRAM, YOUTUBE, OTHER;

    @Composable
    fun label(): String = when (this) { INSTAGRAM -> "Instagram"; YOUTUBE -> "YouTube"; OTHER -> stringResource(R.string.fl_video) }

    companion object {
        fun of(url: String): VideoPlatform {
            val host = runCatching { java.net.URI(url.trim()).host?.lowercase() }.getOrNull().orEmpty().removePrefix("www.").removePrefix("m.")
            return when {
                host == "instagram.com" || host.endsWith(".instagram.com") -> INSTAGRAM
                host == "youtube.com" || host == "youtu.be" || host.endsWith(".youtube.com") -> YOUTUBE
                else -> OTHER
            }
        }
    }
}

@Composable
internal fun PlatformBadge(platform: VideoPlatform, modifier: Modifier = Modifier, size: Dp = 38.dp) {
    val brush = when (platform) {
        VideoPlatform.INSTAGRAM -> Brush.linearGradient(listOf(Color(0xFF7B3FC4), Color(0xFFD92E7F), Color(0xFFF9A13C)))
        VideoPlatform.YOUTUBE -> SolidColor(Color(0xFFE02020))
        VideoPlatform.OTHER -> SolidColor(Color(0xFF5A574F))
    }
    val icon: ImageVector = when (platform) { VideoPlatform.INSTAGRAM -> Icons.Outlined.PhotoCamera; VideoPlatform.YOUTUBE -> Icons.Filled.PlayArrow; VideoPlatform.OTHER -> Icons.Outlined.Link }
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.29f)).background(brush), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size * 0.6f), tint = Color.White) }
}

/** Amarillo para los de más de 1,70; turquesa para los de menos; nada si sirve a todos. */
@Composable
internal fun HeightTag(category: String?, modifier: Modifier = Modifier) {
    val (text, color) = when (category) { "TALL" -> "↑ +1,70" to TallColor; "SHORT" -> "↓ −1,70" to ShortColor; else -> return }
    Text(
        text, modifier.clip(CircleShape).background(color).padding(horizontal = 8.dp, vertical = 4.dp), color = Color(0xFF1C1C1A),
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, platformStyle = NoFontPadding)
    )
}

internal val TallColor = Color(0xFFFFD23F)
internal val ShortColor = Color(0xFF4FE0D2)

/** Poner un vídeo: el enlace, a quién le sirve y de quién es. */
@Composable
internal fun AddVideoSheet(of: VideosOf, onAdd: (url: String, height: String?, author: String?, done: (Boolean) -> Unit) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var url by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var height by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var author by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val valid = isVideoLink(url)
    val failed = stringResource(R.string.fl_video_failed)
    FloatingSheet(stringResource(R.string.fl_add_video), onDismiss, footer = {
        FloatingTextButton(stringResource(R.string.fl_add_video_button), Modifier.fillMaxWidth(), enabled = valid && !sending) {
            sending = true
            onAdd(url.trim(), height, author.trim().removePrefix("@").ifEmpty { null }?.let { "@$it" }) { ok ->
                sending = false
                if (!ok) android.widget.Toast.makeText(context, failed, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }) {
        LinkBox(of, url, valid) { url = it }
        Text(stringResource(R.string.fl_video_for_whom), Modifier.padding(top = 14.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeightCard(stringResource(R.string.fl_for_everyone), listOf(22, 30), height == null, MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.background, Modifier.weight(1f)) { height = null }
            HeightCard(stringResource(R.string.fl_height_tall), listOf(36), height == "TALL", TallColor, Color(0xFF1C1C1A), Modifier.weight(1f)) { height = "TALL" }
            HeightCard(stringResource(R.string.fl_height_short_people), listOf(24), height == "SHORT", ShortColor, Color(0xFF1C1C1A), Modifier.weight(1f)) { height = "SHORT" }
        }
        SheetField(author, { author = it }, stringResource(R.string.fl_video_author), Modifier.padding(vertical = 12.dp), leading = {
            Icon(Icons.Outlined.AlternateEmail, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        })
    }
}

/** Mismo criterio que el servidor: solo http(s) y con dominio. */
internal fun isVideoLink(url: String): Boolean = Regex("^https?://[^\\s/]+\\.\\S+$", RegexOption.IGNORE_CASE).matches(url.trim())

/** Pegar el enlace; en cuanto vale, enseña qué se va a poner. */
@Suppress("DEPRECATION")
@Composable
private fun LinkBox(of: VideosOf, url: String, valid: Boolean, onChange: (String) -> Unit) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val terra = MaterialTheme.colorScheme.primary
    val action = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    val panel = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp)
    if (valid) {
        val platform = VideoPlatform.of(url)
        Row(panel, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.clip(RoundedCornerShape(14.dp))) { LineCover(of, 78.dp, 104.dp); PlatformBadge(platform, Modifier.padding(6.dp), 24.dp) }
            Column(Modifier.weight(1f)) {
                Text(platform.label(), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp))
                Text(url.trim().removePrefix("https://").removePrefix("http://").removePrefix("www."), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
                Text(stringResource(R.string.fl_change_link), Modifier.clickable { onChange("") }.padding(vertical = 8.dp), color = terra, style = action)
            }
        }
        return
    }
    Column(panel, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { PlatformBadge(VideoPlatform.INSTAGRAM); PlatformBadge(VideoPlatform.YOUTUBE) }
        Text(stringResource(R.string.fl_paste_link), color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
        SheetField(url, onChange, "https://", onCard = true, trailing = {
            Text(stringResource(R.string.fl_paste), Modifier.clip(CircleShape).clickable(role = Role.Button) { clipboard.getText()?.text?.let(onChange) }.padding(horizontal = 12.dp, vertical = 10.dp), color = terra, style = action)
        })
        if (url.isNotBlank()) Text(stringResource(R.string.fl_link_wrong), color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
    }
}

@Composable
private fun HeightCard(label: String, people: List<Int>, on: Boolean, color: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    val fg = if (on) content else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(if (on) color else MaterialTheme.colorScheme.surface)
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.height(42.dp), verticalAlignment = Alignment.Bottom) { people.forEach { Icon(Icons.Filled.Person, null, Modifier.size(it.dp), tint = fg) } }
        Text(label, color = if (on) content else MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
    }
}
