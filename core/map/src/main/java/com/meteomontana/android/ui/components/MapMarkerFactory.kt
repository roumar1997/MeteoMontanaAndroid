package com.meteomontana.android.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import org.maplibre.android.annotations.Icon
import org.maplibre.android.annotations.IconFactory
import kotlin.math.cos
import kotlin.math.sin

/**
 * FÁBRICA DE MARCADORES del mapa — todos los bitmaps de pines de Cumbre en un
 * solo sitio (espejo de `MarkerRenderer.swift` en iOS; si cambias un pin aquí,
 * revisa allí).
 *
 * Única responsabilidad: ASPECTO VISUAL de los marcadores. Aquí no hay lógica
 * de mapa, ni de datos, ni de flujo — solo Canvas → Bitmap y la caché de
 * iconos de MapLibre. Los usan `SchoolMap.kt` (placeMarkers) y
 * `FullScreenMapDialog.kt` (mapa del admin).
 */

/** Color terra de las piedras: el muro usa el MISMO color (solo que como línea). */
const val PIEDRA_COLOR = "#C2410C"

/**
 * Caché de iconos de marcador. Sin ella, cada re-sincronización registra
 * sprites NUEVOS en el atlas de texturas de MapLibre (fromBitmap = id único);
 * tras muchas re-sync el atlas se corrompe y los markers se pintan como
 * bandas rayadas gigantes por el mapa (visto al hacer zoom en La Pedriza).
 * Reutilizar el mismo Icon por clave lo evita de raíz.
 *
 * **La clave incluye QUÉ MAPA lo creó**, y no es un detalle: un `Icon` pertenece
 * al atlas del MapView que lo fabricó. Cuando el mapa se recrea —al pasar a
 * pantalla completa, al cambiar de estilo, al volver a entrar— los iconos
 * guardados apuntan a un atlas que ya no existe, y el mapa nuevo los pinta como
 * bandas estiradas. Era exactamente el mismo síntoma que la caché venía a
 * evitar, pero por la otra punta: la caché sobrevivía al mapa.
 */
private val iconCache = HashMap<Pair<Int, String>, Icon>()

fun cachedIcon(
    factory: IconFactory,
    key: String,
    make: () -> Bitmap
): Icon {
    val delMapa = System.identityHashCode(factory) to key
    // Al aparecer un mapa nuevo, lo del anterior ya no sirve: fuera, o la
    // memoria crece sin fin mientras se navega.
    if (iconCache.keys.none { it.first == delMapa.first }) iconCache.clear()
    return iconCache.getOrPut(delMapa) { factory.fromBitmap(make()) }
}

/** Versión atenuada (alpha ~35%) del bitmap si [faded]; tal cual si no. */
fun Bitmap.fadedIf(faded: Boolean): Bitmap {
    if (!faded) return this
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 90 }
    c.drawBitmap(this, 0f, 0f, paint)
    return out
}

/** Marker fantasma terra con ★ para la posición candidata. */

/** Punto numerado de la polilínea del muro en construcción (preview del trazado). */
fun wallPointBitmap(number: Int): Bitmap {
    val size = 56
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(PIEDRA_COLOR)
    }
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = android.graphics.Color.WHITE
    }
    c.drawCircle(size / 2f, size / 2f, 20f, fill)
    c.drawCircle(size / 2f, size / 2f, 20f, border)
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; textSize = 24f
        textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }
    c.drawText(number.toString(), size / 2f, size / 2f + 9f, txt)
    return bmp
}

/** Rótulo blanco con letra oscura. El mapa centra la imagen: va en la mitad de abajo y queda justo debajo del punto. */
fun mapLabelBitmap(text: String, density: Float): Bitmap {
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1C1C1A")
        textSize = 11f * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val gap = 3f * density
    val chip = 18f * density
    val w = ink.measureText(text) + 16f * density
    val half = gap + chip + density
    val bmp = Bitmap.createBitmap(kotlin.math.ceil(w + 2 * density).toInt(), kotlin.math.ceil(half * 2).toInt(), Bitmap.Config.ARGB_8888)
    val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(240, 255, 255, 255) }
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(70, 0, 0, 0) }
    val c = Canvas(bmp)
    fun pill(grow: Float, paint: Paint) =
        c.drawRoundRect(density - grow, half + gap - grow, density + w + grow, half + gap + chip + grow, chip / 2 + grow, chip / 2 + grow, paint)
    pill(density * 0.8f, edge)
    pill(0f, paper)
    c.drawText(text, bmp.width / 2f, half + gap + chip / 2 - (ink.ascent() + ink.descent()) / 2, ink)
    return bmp
}

/** El nombre de una zona con su número de piedras en terracota, centrado en su punto. Espejo de `MarkerRenderer.areaLabel` (iOS). */
fun areaLabelBitmap(name: String, count: Int, density: Float): Bitmap {
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f * density; typeface = Typeface.DEFAULT_BOLD }
    val number = if (count > 0) "  $count" else ""
    val w = ink.measureText(name + number) + 16f * density
    val h = 20f * density
    val bmp = Bitmap.createBitmap(kotlin.math.ceil(w + 2 * density).toInt(), kotlin.math.ceil(h + 2 * density).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    fun pill(grow: Float, argb: Int) = c.drawRoundRect(
        density - grow, density - grow, density + w + grow, density + h + grow, h / 2 + grow, h / 2 + grow, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb }
    )
    pill(density * 0.8f, android.graphics.Color.argb(70, 0, 0, 0))
    pill(0f, android.graphics.Color.argb(240, 255, 255, 255))
    val y = density + h / 2 - (ink.ascent() + ink.descent()) / 2
    ink.color = android.graphics.Color.parseColor("#1C1C1A")
    c.drawText(name, 9f * density, y, ink)
    ink.color = android.graphics.Color.parseColor(PIEDRA_COLOR)
    c.drawText(number, 9f * density + ink.measureText(name), y, ink)
    return bmp
}

/** La piedra vista de lejos: el icono de su modalidad, pequeño y sin número. Espejo de `MarkerRenderer.smallBlock` (iOS). */
fun smallBlockBitmap(ctx: android.content.Context, discipline: String): Bitmap? {
    val density = ctx.resources.displayMetrics.density
    val route = discipline.equals("ROUTE", ignoreCase = true)
    val src = android.graphics.BitmapFactory.decodeResource(
        ctx.resources, if (route) com.meteomontana.android.core.map.R.drawable.kind_route else com.meteomontana.android.core.map.R.drawable.kind_boulder,
        android.graphics.BitmapFactory.Options().apply { inScaled = false }
    ) ?: return null
    val edge = 1.6f * density
    val h = (if (route) 17f else 13f) * density
    val box = RectF(edge * 2, edge * 2, edge * 2 + h * src.width / src.height, edge * 2 + h)
    val bmp = Bitmap.createBitmap((box.right + edge * 2).toInt(), (box.bottom + edge * 2).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    fun ink(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
    }
    val white = ink(android.graphics.Color.WHITE)
    for (i in 0 until 12) {
        val a = i / 12f * (Math.PI * 2).toFloat()
        c.drawBitmap(src, null, RectF(box).apply { offset(cos(a) * edge, sin(a) * edge) }, white)
    }
    c.drawBitmap(src, null, box, ink(android.graphics.Color.parseColor(PIEDRA_COLOR)))
    return bmp
}

/**
 * Pin de piedra (BLOCK). Polígono irregular terra con el nombre dentro.
 * Usa el mismo helper compartido que el mapa del admin para coherencia visual.
 */
fun blockBitmap(label: String): Bitmap = pinBitmapBoulder(
    label = label.takeIf { it.isNotBlank() } ?: "?",
    fillColor = android.graphics.Color.parseColor("#C2410C"),
    sizeDp = 22   // ↓ Más pequeñas: en zonas con muchas piedras juntas, no se solapan tanto.
)

/**
 * Pin de piedra con el ICONO de su modalidad: crashpad (BOULDER) o mosquetón
 * (ROUTE), con contorno blanco y el nombre corto en una chapa en la esquina.
 * Espejo de `MarkerRenderer.block` (iOS): lienzo de 64x58 "dp" a 3 px/dp como
 * el resto de pines. Devuelve null si la modalidad no es conocida (el llamador
 * cae al polígono de roca de siempre).
 */
fun blockKindBitmap(ctx: android.content.Context, label: String, discipline: String): Bitmap? {
    val route = discipline.equals("ROUTE", ignoreCase = true)
    if (!route && !discipline.equals("BOULDER", ignoreCase = true)) return null
    val opts = android.graphics.BitmapFactory.Options().apply { inScaled = false }
    val src = android.graphics.BitmapFactory.decodeResource(
        ctx.resources,
        if (route) com.meteomontana.android.core.map.R.drawable.kind_route else com.meteomontana.android.core.map.R.drawable.kind_boulder,
        opts
    ) ?: return null

    val k = 3f
    val canvasW = (64 * k).toInt()
    val canvasH = (58 * k).toInt()
    val iconH = (if (route) 46f else 36f) * k
    val iconW = iconH * src.width / src.height
    val left = (canvasW - iconW) / 2f - 3 * k
    val top = canvasH - iconH - 3 * k
    val dst = RectF(left, top, left + iconW, top + iconH)
    val terra = android.graphics.Color.parseColor(PIEDRA_COLOR)

    val bmp = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)

    // Contorno blanco: el icono en blanco desplazado en 8 direcciones.
    val white = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(android.graphics.Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
    }
    for (i in 0 until 8) {
        val a = i / 8f * (Math.PI * 2).toFloat()
        val off = RectF(dst).apply { offset(cos(a) * 2 * k, sin(a) * 2 * k) }
        c.drawBitmap(src, null, off, white)
    }
    val tinted = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(terra, android.graphics.PorterDuff.Mode.SRC_IN)
    }
    c.drawBitmap(src, null, dst, tinted)

    // Chapa con el nombre corto, dentro del lienzo.
    val short = label.trim().let { if (it.isEmpty()) "B" else it.take(2).uppercase() }
    val r = (if (short.length > 1) 11f else 10f) * k
    val cx = minOf(dst.right, canvasW - r - k)
    val cy = maxOf(dst.top + 2 * k, r + k)
    c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    c.drawCircle(cx, cy, r - k, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = terra; style = Paint.Style.STROKE; strokeWidth = 2 * k
    })
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#7A2412")
        textAlign = Paint.Align.CENTER
        textSize = (if (short.length > 1) 10f else 12f) * k
        typeface = Typeface.DEFAULT_BOLD
    }
    c.drawText(short, cx, cy - (txt.ascent() + txt.descent()) / 2f, txt)
    return bmp
}

/**
 * Punto azul "mi ubicación": disco azul con borde blanco y halo suave. Con
 * [headingDeg] (brújula) añade un cono de dirección hacia donde apunta el
 * móvil — para orientarse buscando la piedra.
 */
fun userDotBitmap(headingDeg: Float? = null): Bitmap {
    val sizePx = 72
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f
    if (headingDeg != null) {
        // Cono translúcido apuntando al rumbo (norte = arriba).
        canvas.save()
        canvas.rotate(headingDeg, cx, cx)
        val cone = android.graphics.Path().apply {
            moveTo(cx, cx)
            lineTo(cx - 13f, cx - 32f)
            lineTo(cx + 13f, cx - 32f)
            close()
        }
        canvas.drawPath(cone, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(120, 30, 100, 220) })
        canvas.restore()
    }
    val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(50, 30, 100, 220) }
    canvas.drawCircle(cx, cx, 22f, halo)
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    canvas.drawCircle(cx, cx, 12f, border)
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(30, 100, 220) }
    canvas.drawCircle(cx, cx, 9f, dot)
    return bmp
}

/** Bitmap circular con relleno [colorInt], borde blanco, letra centrada. Para PARKING/ZONE. */
fun pinBitmap(colorInt: Int, letter: String, sizeDp: Int = 40): Bitmap {
    val size = (sizeDp * 3).coerceAtLeast(64)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val r = size / 2f - 4f

    canvas.drawCircle(cx, cy, r, Paint().apply {
        color = android.graphics.Color.WHITE; isAntiAlias = true
    })
    canvas.drawCircle(cx, cy, r - 4f, Paint().apply {
        color = colorInt; isAntiAlias = true
    })
    canvas.drawText(letter, cx, cy + size * 0.13f, Paint().apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = size * 0.5f; isFakeBoldText = true; isAntiAlias = true
    })
    return bmp
}

/**
 * Bitmap con forma de piedra: polígono irregular de 7 vértices con jitter
 * en los radios (parece roca natural). Relleno [fillColor], borde blanco grueso,
 * sombra inferior sutil y el [label] centrado en blanco.
 */
fun pinBitmapBoulder(label: String, fillColor: Int, sizeDp: Int = 44): Bitmap {
    val size = (sizeDp * 3).coerceAtLeast(80)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val baseR = size / 2f - 6f

    // Jitter pseudo-aleatorio determinista (basado en hash del label para que la
    // misma piedra siempre tenga la misma forma)
    val seed = label.hashCode()
    fun jitter(i: Int): Float {
        val v = (seed xor (i * 2654435761.toInt())) and 0xFFFF
        // 0.78..1.0
        return 0.78f + (v % 1000) / 1000f * 0.22f
    }

    // Construir polígono de 7 vértices con radio aleatorio
    val vertexCount = 7
    val path = android.graphics.Path()
    for (i in 0 until vertexCount) {
        val angle = (Math.PI * 2 * i / vertexCount).toFloat() - (Math.PI / 2).toFloat()
        val r = baseR * jitter(i)
        val x = cx + r * cos(angle)
        val y = cy + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()

    // Sombra inferior sutil
    canvas.drawOval(
        cx - baseR * 0.7f, cy + baseR * 0.7f,
        cx + baseR * 0.7f, cy + baseR * 0.95f,
        Paint().apply {
            color = android.graphics.Color.argb(60, 0, 0, 0); isAntiAlias = true
        }
    )

    // Borde blanco (path expandido — dibujamos blanco grueso bajo el relleno)
    canvas.drawPath(path, Paint().apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 12f; strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    })

    // Relleno
    canvas.drawPath(path, Paint().apply {
        color = fillColor; isAntiAlias = true
        style = Paint.Style.FILL
    })

    // Sombreado interno arriba-izquierda (un poco más claro)
    canvas.drawPath(path, Paint().apply {
        color = android.graphics.Color.argb(40, 255, 255, 255); isAntiAlias = true
        style = Paint.Style.FILL
    })

    // Texto
    val textSize = if (label.length <= 2) size * 0.42f else size * 0.32f
    canvas.drawText(label, cx, cy + textSize * 0.35f, Paint().apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        this.textSize = textSize; isFakeBoldText = true; isAntiAlias = true
        setShadowLayer(4f, 0f, 1f, android.graphics.Color.argb(180, 0, 0, 0))
    })

    return bmp
}
