package com.meteomontana.android.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.BubbleLabelSide
import com.meteomontana.android.domain.util.ClimbedSchool
import com.meteomontana.android.domain.util.SchoolBubble
import com.meteomontana.android.domain.util.SchoolBubbles
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.ui.components.pinmap.MapPin
import com.meteomontana.android.ui.components.pinmap.PinMap
import com.meteomontana.android.ui.components.pinmap.PinMapPadding
import com.meteomontana.android.ui.components.pinmap.PinMapState
import com.meteomontana.android.ui.components.pinmap.PinPainter
import com.meteomontana.android.util.AppText

private const val SEP = "|"

/** A los lados se libran los botones del mapa; arriba y abajo, un poco de aire con las tarjetas. */
private val SIDE = 56.dp
private val BREATH = 8.dp

/** Acercarse menos de esto no separa nada: se enseña la lista. */
private const val USEFUL_ZOOM = 0.4

/** Más cerca que esto del encuadre general, sale el botón de volver a verlas todas. */
private const val ZOOMED_IN = 0.6

/** El mapa del perfil visto desde fuera: qué se ha tocado y si se está lejos del encuadre de todas las escuelas. */
class ProfileMapState(val pins: PinMapState) {
    /** Lo que queda libre entre las tarjetas, en puntos. */
    internal var room = DpSize.Zero

    internal fun frame(schools: List<ClimbedSchool>) =
        SchoolBubbles.frameIn(schools, room.width.value.toDouble(), room.height.value.toDouble(), ::bubbleLabel)

    internal var homeZoom by mutableDoubleStateOf(Double.NaN)

    /** Escuelas del círculo tocado; vacío = nada. */
    var picked by mutableStateOf<List<ClimbedSchool>>(emptyList())

    val zoomedIn: Boolean get() = !homeZoom.isNaN() && pins.zoom > homeZoom + ZOOMED_IN

    fun showAll(schools: List<ClimbedSchool>) {
        val all = frame(schools) ?: return
        homeZoom = pins.zoomFor(all) ?: homeZoom
        pins.fit(all)
    }

    internal fun tap(schools: List<ClimbedSchool>) {
        val frame = frame(schools) ?: return
        val gain = (pins.zoomFor(frame) ?: pins.zoom) - pins.zoom
        if (schools.size == 1 || SchoolBubbles.sameSpot(schools) || gain < USEFUL_ZOOM) picked = schools else pins.fit(frame)
    }
}

/** Las escuelas donde ha escalado: círculos con cuántos ascensos y el color del grado más duro. */
@Composable
internal fun ProfileMap(schools: List<ClimbedSchool>, state: ProfileMapState, top: Dp, bottom: Dp, ready: Boolean, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val context = LocalContext.current
    val painter = remember(context) { ProfilePinPainter(context) }
    val bubbles = remember(schools, state.pins.zoom) { SchoolBubbles.group(schools, state.pins.zoom, ::bubbleLabel) }
    val room = DpSize((maxWidth - SIDE * 2).coerceAtLeast(0.dp), (maxHeight - top - bottom - BREATH * 2).coerceAtLeast(0.dp))
    SideEffect { state.room = room }
    val frame = remember(schools, room) { SchoolBubbles.frameIn(schools, room.width.value.toDouble(), room.height.value.toDouble(), ::bubbleLabel) }
    val key = remember(schools) { schools.joinToString { it.id } }
    PinMap(
        pins = remember(bubbles) { bubbles.map(::pinOf) }, painter = painter, state = state.pins,
        onSelect = { id -> bubbles.firstOrNull { it.main.id == id }?.let { state.tap(it.schools) } },
        modifier = Modifier.fillMaxSize(), frame = frame.takeIf { ready }, frameKey = key, padding = PinMapPadding(top, bottom, sides = SIDE, breath = BREATH)
    )
    // Otra persona u otras escuelas, o el sitio libre cambia: el encuadre general es otro.
    LaunchedEffect(key, ready, top, bottom, state.pins.fittedKey) {
        if (ready && frame != null) state.pins.zoomFor(frame)?.let { state.homeZoom = it }
    }
}

/** «Zarzalejo» o «Zarzalejo y 3 más». */
internal fun bubbleLabel(schools: List<ClimbedSchool>): String =
    if (schools.size == 1) schools.first().name else AppText.get(R.string.pf_bubble_more, schools.first().name, schools.size - 1)

private fun pinOf(b: SchoolBubble): MapPin {
    val image = listOf("bubble", b.ascents, b.maxGrade.orEmpty(), b.size, b.side.name, bubbleLabel(b.schools)).joinToString(SEP)
    return MapPin(b.main.id, b.main.lat, b.main.lon, image, order = b.ascents)
}

/** Pinta los círculos. El lienzo es simétrico: así el centro del dibujo cae siempre en la escuela. */
private class ProfilePinPainter(context: Context) : PinPainter {
    private val k = context.resources.displayMetrics.density
    private val sans: Typeface = runCatching {
        ResourcesCompat.getFont(context, com.meteomontana.android.core.designsystem.R.font.inter_variable)
    }.getOrNull() ?: Typeface.DEFAULT

    override fun paint(key: String): Bitmap? {
        val p = key.split(SEP, limit = 6)
        if (p.size < 6 || p[0] != "bubble") return null
        return bubble(p[1], p[2], p[3].toFloat() * k, BubbleLabelSide.valueOf(p[4]), p[5])
    }

    private fun bubble(count: String, grade: String, diameter: Float, side: BubbleLabelSide, name: String): Bitmap {
        val r = diameter / 2f
        val label = text(11.5f, android.graphics.Color.WHITE).apply { setShadowLayer(3f * k, 0f, k, android.graphics.Color.BLACK) }
        val nameWidth = if (side == BubbleLabelSide.NONE) 0f else label.measureText(name)
        val beside = side == BubbleLabelSide.LEFT || side == BubbleLabelSide.RIGHT
        val halfW = (if (beside) r + 3f * k + nameWidth else maxOf(r, nameWidth / 2f)) + EDGE * k
        val halfH = r + (if (beside) 0f else LABEL * k) + EDGE * k
        val bmp = Bitmap.createBitmap((halfW * 2).toInt(), (halfH * 2).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawCircle(halfW, halfH, r, fill(ring(grade)).apply { setShadowLayer(4f * k, 0f, k, SHADOW) })
        c.drawCircle(halfW, halfH, r - 3f * k, fill(android.graphics.Color.WHITE))
        val number = text(12.5f, INK)
        c.drawText(count, halfW, halfH.centred(number), number)
        when (side) {
            BubbleLabelSide.BELOW -> c.drawText(name, halfW, (halfH + r + LABEL * k / 2f).centred(label), label)
            BubbleLabelSide.ABOVE -> c.drawText(name, halfW, (halfH - r - LABEL * k / 2f).centred(label), label)
            BubbleLabelSide.RIGHT -> c.drawText(name, halfW + r + 3f * k + nameWidth / 2f, halfH.centred(label), label)
            BubbleLabelSide.LEFT -> c.drawText(name, halfW - r - 3f * k - nameWidth / 2f, halfH.centred(label), label)
            BubbleLabelSide.NONE -> Unit
        }
        return bmp
    }

    private fun ring(grade: String): Int = gradeArgb(grade.ifEmpty { null }).let { (argb, _, light) -> if (light) EASY else argb.toInt() }

    private fun Float.centred(p: Paint): Float = this - (p.descent() + p.ascent()) / 2f

    private fun fill(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb }

    private fun text(size: Float, argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = argb; textSize = size * k; textAlign = Paint.Align.CENTER; typeface = sans; isFakeBoldText = true
    }

    private companion object {
        const val EDGE = 6f
        const val LABEL = 15f
        const val INK = 0xFF1C1C1A.toInt()
        const val EASY = 0xFFC9C2AE.toInt()
        const val SHADOW = 0x73000000
    }
}
