package com.meteomontana.android.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.ui.components.FullScreenPhotoDialog
import com.meteomontana.android.ui.components.RetryImage
import com.meteomontana.android.ui.components.TopoFill
import com.meteomontana.android.ui.components.TopoLine
import com.meteomontana.android.ui.components.parseLineStroke
import com.meteomontana.android.ui.components.rememberListImageRequest
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans

/** Lo que se supone de una foto hasta que llega. */
private const val UNKNOWN_RATIO = 0.75f

/** Ni una foto altísima llena la pantalla ni una panorámica se queda en una raya. */
private val SHOWN_RATIOS = 0.66f..2.2f

/**
 * La foto a todo el ancho, con su altura. En un encadene se dibuja solo su línea, bien marcada; en una piedra o una vía nueva,
 * todas las de esa foto. Si quien publica puso una foto suya, va en la esquina (o en grande si la piedra no tiene).
 */
@Composable
internal fun FeedPostPhoto(post: FeedPost, onOpenStone: () -> Unit) {
    var zoomed by remember { mutableStateOf<String?>(null) }
    val stone = post.photoPath?.takeIf { it.isNotBlank() }
    val own = post.photoUrl?.takeIf { it.isNotBlank() }
    if (stone != null) {
        val lines = remember(post.blockLines, post.linePath) { post.drawnLines() }
        var ratio by rememberSaveable(stone) { mutableFloatStateOf(UNKNOWN_RATIO) }
        Box(Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(SHOWN_RATIOS)).clickable(onClick = onOpenStone)) {
            TopoFill(stone, lines, Modifier.fillMaxSize(), focusedIndex = if (post.isAscent && lines.isNotEmpty()) 0 else null) { ratio = it }
            if (post.otherFacesLines > 0) OtherPhotosTag(post, Modifier.align(Alignment.BottomStart))
            if (own != null) {
                val shape = RoundedCornerShape(14.dp)
                AsyncImage(
                    own, stringResource(R.string.feed_celebration_photo), contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(88.dp, 110.dp).clip(shape).border(2.dp, Color.White, shape).clickable { zoomed = own }
                )
            }
        }
    } else if (own != null) {
        RetryImage(
            rememberListImageRequest(own), stringResource(R.string.feed_celebration_photo), contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().clickable { zoomed = own }, failedModifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
        )
    }
    zoomed?.let { FullScreenPhotoDialog(photoUrl = it, onDismiss = { zoomed = null }) }
}

/** Las líneas que hay en otras fotos no se pueden dibujar en esta: se dice cuántas son. */
@Composable
private fun OtherPhotosTag(post: FeedPost, modifier: Modifier) = Text(
    pluralStringResource(if (post.isRoute) R.plurals.fd_other_routes else R.plurals.fd_other_boulders, post.otherFacesLines, post.otherFacesLines),
    modifier.padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 10.dp, vertical = 5.dp),
    color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, platformStyle = NoFontPadding)
)

private fun FeedPost.drawnLines(): List<TopoLine> {
    val all = blockLines.orEmpty().mapNotNull { topoLine(it.name, it.grade, it.startType, it.linePath) }
    return all.ifEmpty { listOfNotNull(topoLine(lineName, grade, startType, linePath)) }
}

private fun topoLine(name: String?, grade: String?, start: String?, path: String?): TopoLine? =
    parseLineStroke(path).points.takeIf { it.isNotEmpty() }?.let { TopoLine(name = name, grade = grade, startType = start, points = it) }
