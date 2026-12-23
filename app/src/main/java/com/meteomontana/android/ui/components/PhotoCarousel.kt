package com.meteomontana.android.ui.components

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.meteomontana.android.R
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import kotlinx.coroutines.launch

/** Una foto del carrusel y qué líneas lleva: de la [firstNumber] en adelante, [count] líneas. */
data class CarouselPhoto(val url: String?, val firstNumber: Int, val count: Int) {
    /** «4» o «4–6». */
    val numbers: String get() = if (count > 1) "$firstNumber–${firstNumber + count - 1}" else "$firstNumber"
}

/** Varias fotos de la misma piedra: se pasan con el dedo o tocando su miniatura, que dice qué líneas lleva. Con una sola, solo la foto. */
@Composable
fun PhotoCarousel(photos: List<CarouselPhoto>, pager: PagerState, modifier: Modifier = Modifier, page: @Composable (Int) -> Unit) {
    if (photos.size == 1) {
        Box(modifier) { page(0) }
        return
    }
    val scope = rememberCoroutineScope()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            HorizontalPager(pager, pageSpacing = 8.dp) { page(it) }
            Text(
                stringResource(R.string.fl_photo_n_of, pager.currentPage + 1, photos.size),
                Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, platformStyle = NoFontPadding)
            )
        }
        Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { i, photo -> CarouselThumb(photo, i == pager.currentPage) { scope.launch { pager.animateScrollToPage(i) } } }
        }
    }
}

@Composable
private fun CarouselThumb(photo: CarouselPhoto, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.alpha(if (on) 1f else 0.6f).clip(shape).clickable(onClick = onClick)) {
        AsyncImage(
            ImageRequest.Builder(LocalContext.current).data(photo.url).size(240).build(), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp, 46.dp).clip(shape).border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
        )
        Text(
            photo.numbers, Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, platformStyle = NoFontPadding)
        )
    }
}
