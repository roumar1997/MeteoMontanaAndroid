package com.meteomontana.android.ui.screens.detail.stone

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.PhotoCarousel
import com.meteomontana.android.ui.components.TopoPhotoViewer
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.toTopoLines
import com.meteomontana.android.ui.components.photoFrameRatio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.meteomontana.android.ui.theme.Sans

/** Las fotos de la piedra con sus líneas: se pasan con el dedo y se amplían con dos. La línea elegida va gruesa y el resto fino. */
@Composable
internal fun StonePhotos(faces: List<StoneFace>, pager: PagerState, selected: String?) {
    val shown = remember(faces) { faces.filter { it.photo != null } }
    val photos = remember(faces) { faces.photos() }
    if (photos.isEmpty()) {
        Column(
            Modifier.fillMaxWidth().floatingCard().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.Landscape, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
            Text(stringResource(R.string.fl_stone_no_photo), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp))
        }
        return
    }
    var ratio by remember(faces) { mutableStateOf<Float?>(null) }
    PhotoCarousel(photos, pager) { i ->
        val face = shown[i]
        TopoPhotoViewer(
            face.photo!!, remember(face) { face.lines.map { it.line }.toTopoLines() },
            Modifier.fillMaxWidth().aspectRatio(photoFrameRatio(ratio)).clip(RoundedCornerShape(16.dp)),
            focusedIndex = face.lines.indexOfFirst { it.line.id == selected }.takeIf { it >= 0 }, firstNumber = photos[i].firstNumber,
            // El hueco se queda con la forma de la primera foto: si cambiara al pasarlas, saltaría toda la pantalla.
            onRatio = { if (i == 0) ratio = it }
        )
    }
}

/** Cabecera de un grupo de líneas: la miniatura de su foto y cuántas hay. Tocarla lleva a esa foto. */
@Composable
internal fun FaceHeader(face: StoneFace, number: Int, count: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (face.photo != null) AsyncImage(
            ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(face.photo).size(140).build(), contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(32.dp, 27.dp).clip(RoundedCornerShape(7.dp))
        )
        Text(
            if (face.photo != null) stringResource(R.string.fl_photo_number, number) else stringResource(R.string.fl_no_photo),
            color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        )
        Text(count, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
    }
}
