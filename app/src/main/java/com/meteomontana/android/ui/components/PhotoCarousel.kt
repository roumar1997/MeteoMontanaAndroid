package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.platform.LocalConfiguration
import com.meteomontana.android.domain.util.PhotoFill
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import kotlin.math.abs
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

/** Una foto del carrusel y qué líneas lleva: desde la [firstNumber], [count] líneas; con [step] -1, contando hacia atrás. */
data class CarouselPhoto(val url: String?, val firstNumber: Int, val count: Int, val step: Int = 1) {
    /** «4» o «4–6». */
    val numbers: String get() = (firstNumber + (count - 1).coerceAtLeast(0) * step).let { last -> if (count > 1) "${minOf(firstNumber, last)}–${maxOf(firstNumber, last)}" else "$firstNumber" }
}

/** Lo que se supone de una foto hasta que llega: la mayoría son verticales de móvil. */
private const val UNKNOWN_RATIO = 0.75f

/** La forma de cada foto (ancho entre alto), que solo se sabe al cargarla. */
@Stable
class PhotoRatios {
    private val known = mutableStateMapOf<Int, Float>()
    operator fun get(page: Int): Float = known[page] ?: UNKNOWN_RATIO
    operator fun set(page: Int, ratio: Float) { known[page] = ratio }

    /** La forma del hueco mientras se pasa de una a otra: crece o encoge con el dedo. [frame] = el hueco que le toca a cada forma. */
    fun between(page: Int, offset: Float, frame: (Float) -> Float = { it }): Float {
        val next = if (offset < 0) page - 1 else page + 1
        val from = 1 / frame(get(page))
        return 1 / (from + (1 / frame(get(next)) - from) * abs(offset))
    }
}

/**
 * Las fotos de una piedra, a todo el ancho y cada una con su altura; una muy alta se queda en parte de la pantalla
 * ([PhotoFill.frameRatio]). Se pasan con el dedo o tocando su miniatura, que dice qué líneas lleva y va encima: debajo de una foto
 * alta no se vería. Con una sola, solo la foto.
 */
@Composable
fun PhotoCarousel(photos: List<CarouselPhoto>, pager: PagerState, modifier: Modifier = Modifier, ratios: PhotoRatios = remember(photos) { PhotoRatios() }, page: @Composable (Int) -> Unit) = BoxWithConstraints(modifier) {
    val screen = LocalConfiguration.current.screenHeightDp
    val frame = { ratio: Float -> PhotoFill.frameRatio(ratio.toDouble(), maxWidth.value.toDouble(), screen.toDouble()).toFloat() }
    if (photos.size == 1) {
        Box(Modifier.fillMaxWidth().aspectRatio(frame(ratios[0])).clip(PhotoShape)) { page(0) }
        return@BoxWithConstraints
    }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { i, photo -> CarouselThumb(photo, i == pager.currentPage) { scope.launch { pager.animateScrollToPage(i) } } }
        }
        Box {
            HorizontalPager(
                pager, Modifier.fillMaxWidth().aspectRatio(ratios.between(pager.currentPage, pager.currentPageOffsetFraction, frame)).clip(PhotoShape),
                pageSpacing = 8.dp, verticalAlignment = Alignment.Top
            ) { i -> Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).fillMaxWidth().aspectRatio(frame(ratios[i])).clip(PhotoShape)) { page(i) } }
            Text(
                stringResource(R.string.fl_photo_n_of, pager.currentPage + 1, photos.size),
                Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, platformStyle = NoFontPadding)
            )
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

private val PhotoShape = RoundedCornerShape(16.dp)
