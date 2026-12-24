package com.meteomontana.android.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.GymKind
import com.meteomontana.android.ui.components.pinmap.CLUSTER_PREFIX
import com.meteomontana.android.ui.components.pinmap.PinPainter
import com.meteomontana.android.ui.theme.scoreColor
import kotlin.math.max

// Los puntos del rediseño: círculo de 34 dp (46 elegido) con sombra. Cada clave dice qué pintar; ver [PinKey].

private const val SEP = "\u0001"
private const val INK = "#1C1C1A"
private const val TERRA = "#C2410C"
private const val RAIN = "#2563C7"
private const val MAX_LABEL = 18

/** Sin nota todavía, gris: en rojo parecería que no se puede escalar. */
private const val NO_SCORE = "#8A857A"

private fun scoreArgb(score: Int?): Int = score?.let { scoreColor(it).toArgb() } ?: NO_SCORE.toColorInt()

/** Claves de dibujo: puntos iguales comparten bitmap. */
object PinKey {
    fun school(score: Int?, wet: Boolean, selected: Boolean, label: String? = null) =
        listOf("school", score ?: "", wet, selected, label.orEmpty()).joinToString(SEP)

    /** Solo el color, sin número: para mapas muy lejanos. */
    fun dot(score: Int?, wet: Boolean) = listOf("dot", score ?: "", wet).joinToString(SEP)

    fun lines(count: Int, score: Int?, selected: Boolean) = listOf("lines", count, score ?: "", selected).joinToString(SEP)

    fun gym(kind: GymKind, selected: Boolean, label: String? = null) =
        listOf("gym", kind.name, selected, label.orEmpty()).joinToString(SEP)

    fun meetups(count: Int, gym: Boolean, selected: Boolean) = listOf("meetups", count, gym, selected).joinToString(SEP)
}

/** Dibuja los puntos de Escuelas, Vías, Rocódromos y Quedadas. */
class SchoolsPinPainter(private val context: Context) : PinPainter {
    private val k = context.resources.displayMetrics.density
    private val sans: Typeface = runCatching {
        ResourcesCompat.getFont(context, com.meteomontana.android.core.designsystem.R.font.inter_variable)
    }.getOrNull() ?: Typeface.DEFAULT

    override fun paint(key: String): Bitmap? {
        if (key.startsWith(CLUSTER_PREFIX)) return cluster(key.removePrefix(CLUSTER_PREFIX))
        val p = key.split(SEP)
        return when (p[0]) {
            "school" -> school(p[1].toIntOrNull(), p[2].toBoolean(), p[3].toBoolean(), p[4].ifEmpty { null })
            "dot" -> dot(p[1].toIntOrNull(), p[2].toBoolean())
            "lines" -> filled(p[1], scoreArgb(p[2].toIntOrNull()), p[3].toBoolean())
            "gym" -> gym(GymKind.valueOf(p[1]), p[2].toBoolean(), p[3].ifEmpty { null })
            "meetups" -> meetups(p[1], p[2].toBoolean(), p[3].toBoolean())
            else -> null
        }
    }

    /** Píldora con el icono y cuántas quedadas hay en ese sitio: roca en terracota, rocódromo en azul. */
    private fun meetups(count: String, gym: Boolean, selected: Boolean): Bitmap {
        val color = (if (gym) RAIN else TERRA).toColorInt()
        val icon = 16f * k
        val textSize = 13f * k
        val h = (if (selected) 38f else 32f) * k
        val pad = 7f * k
        val label = paintText(textSize, android.graphics.Color.BLACK).measureText(count)
        val w = max(38f * k, icon + 3f * k + label + 18f * k)
        val bmp = Bitmap.createBitmap((w + pad * 2).toInt(), (h + pad * 2).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val box = RectF(pad, pad, pad + w, pad + h)
        val border = 2.5f * k
        val shadow = fill(color).apply { setShadowLayer(4f * k, 0f, k, android.graphics.Color.argb(115, 0, 0, 0)) }
        if (selected) shadow.color = android.graphics.Color.WHITE
        c.drawRoundRect(box, h / 2f, h / 2f, shadow)
        box.inset(border, border)
        c.drawRoundRect(box, box.height() / 2f, box.height() / 2f, fill(if (selected) color else android.graphics.Color.WHITE))
        val left = pad + (w - icon - 3f * k - label) / 2f
        val top = pad + (h - icon) / 2f
        ContextCompat.getDrawable(context, if (gym) R.drawable.ic_gym else R.drawable.ic_groups)?.mutate()?.apply {
            setTint(if (selected) android.graphics.Color.WHITE else color)
            setBounds(left.toInt(), top.toInt(), (left + icon).toInt(), (top + icon).toInt())
            draw(c)
        }
        text(c, count, left + icon + 3f * k + label / 2f, pad + h / 2f, textSize, if (selected) android.graphics.Color.WHITE else INK.toColorInt())
        return bmp
    }

    private fun school(score: Int?, wet: Boolean, selected: Boolean, label: String?): Bitmap = disc(if (selected) 46f else 34f, label) { c, x, y, r ->
        val color = if (wet) RAIN.toColorInt() else scoreArgb(score)
        c.drawCircle(x, y, r, fill(if (selected) android.graphics.Color.WHITE else color))
        c.drawCircle(x, y, r - 3f * k, fill(if (selected) color else android.graphics.Color.WHITE))
        text(c, score?.toString() ?: "·", x, y, (if (selected) 16f else 12.5f) * k, if (selected) android.graphics.Color.WHITE else INK.toColorInt())
        if (wet) drop(c, x + r * 0.78f, y - r * 0.78f)
    }

    private fun dot(score: Int?, wet: Boolean): Bitmap = disc(11f, null) { c, x, y, r ->
        c.drawCircle(x, y, r, fill(android.graphics.Color.WHITE))
        c.drawCircle(x, y, r - 1.5f * k, fill(if (wet) RAIN.toColorInt() else scoreArgb(score)))
    }

    private fun filled(label: String, color: Int, selected: Boolean): Bitmap = disc(if (selected) 46f else 34f, null) { c, x, y, r ->
        if (selected) c.drawCircle(x, y, r + 3f * k, fill(TERRA.toColorInt()))
        c.drawCircle(x, y, r, fill(android.graphics.Color.WHITE))
        c.drawCircle(x, y, r - 3f * k, fill(color))
        text(c, label, x, y, (if (label.length > 3) 10.5f else 12.5f) * k, android.graphics.Color.WHITE)
    }

    private fun cluster(count: String): Bitmap = filled(count, INK.toColorInt(), false)

    private fun gym(kind: GymKind, selected: Boolean, label: String?): Bitmap = disc(if (selected) 46f else 34f, label) { c, x, y, r ->
        val color = (if (kind == GymKind.MUNICIPAL) RAIN else TERRA).toColorInt()
        c.drawCircle(x, y, r, fill(android.graphics.Color.WHITE))
        c.drawCircle(x, y, r - 3f * k, fill(color))
        val half = (r * 0.56f).toInt()
        ContextCompat.getDrawable(context, gymGlyph(kind))?.mutate()?.apply {
            setTint(android.graphics.Color.WHITE)
            setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
            draw(c)
        }
    }

    /** Lienzo con el círculo centrado y, si hay nombre, su etiqueta debajo (y el mismo hueco arriba, para no mover el centro). */
    private fun disc(diameterDp: Float, label: String?, draw: (Canvas, Float, Float, Float) -> Unit): Bitmap {
        val d = diameterDp * k
        val pad = 7f * k
        val name = label?.let { if (it.length > MAX_LABEL) it.take(MAX_LABEL - 1).trimEnd() + "…" else it }
        val ink = paintText(10.5f * k, INK.toColorInt())
        val chipH = if (name != null) 17f * k else 0f
        val chipW = if (name != null) ink.measureText(name) + 14f * k else 0f
        val w = max(d + pad * 2, chipW + 4 * k)
        val h = d + pad * 2 + chipH * 2
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val x = w / 2f
        val y = h / 2f
        c.drawCircle(x, y + k, d / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.TRANSPARENT; setShadowLayer(4f * k, 0f, k, android.graphics.Color.argb(115, 0, 0, 0))
        })
        draw(c, x, y, d / 2f)
        if (name != null) {
            val top = y + d / 2f + 3f * k
            val rect = RectF(x - chipW / 2f, top, x + chipW / 2f, top + chipH - 2f * k)
            c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, fill(android.graphics.Color.argb(240, 255, 255, 255)))
            text(c, name, x, rect.centerY(), 10.5f * k, INK.toColorInt())
        }
        return bmp
    }

    private fun drop(c: Canvas, x: Float, y: Float) {
        val r = 7f * k
        c.drawCircle(x, y, r, fill(android.graphics.Color.WHITE))
        c.drawCircle(x, y, r - 1.6f * k, fill(RAIN.toColorInt()))
        val p = android.graphics.Path().apply {
            moveTo(x, y - 3.6f * k)
            cubicTo(x + k, y - 2f * k, x + 2.4f * k, y - 0.4f * k, x + 2.4f * k, y + k)
            cubicTo(x + 2.4f * k, y + 3.2f * k, x - 2.4f * k, y + 3.2f * k, x - 2.4f * k, y + k)
            cubicTo(x - 2.4f * k, y - 0.4f * k, x - k, y - 2f * k, x, y - 3.6f * k)
            close()
        }
        c.drawPath(p, fill(android.graphics.Color.WHITE))
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun paintText(size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textSize = size; textAlign = Paint.Align.CENTER; typeface = sans; isFakeBoldText = true
    }

    private fun text(c: Canvas, value: String, x: Float, y: Float, size: Float, color: Int) {
        val p = paintText(size, color)
        c.drawText(value, x, y - (p.descent() + p.ascent()) / 2f, p)
    }
}
