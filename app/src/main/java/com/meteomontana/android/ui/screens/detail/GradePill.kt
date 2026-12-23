package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.ui.components.rememberLineSplit
import com.meteomontana.android.ui.theme.Mono

private val GradePillShape = RoundedCornerShape(9.dp)

/** Hasta 5c+ la línea es blanca en la foto; sobre una tarjeta blanca no se vería, así que la pastilla va en arena. */
internal val EasyGrade = Color(0xFFCDC4AF)

/**
 * Grado en píldora rellena con SU color (el mismo de la app: verde, azul, morado, rojo…). Los grados ≤5c+ (blancos)
 * van en arena con texto oscuro para no perderse sobre el papel. Nada si no hay grado.
 */
@Composable
fun GradePill(
    grade: String?, modifier: Modifier = Modifier, small: Boolean = false, large: Boolean = false,
    /** Si se da la vía, la pastilla pide su reparto por altura: si la altura parte la opinión, son dos colores. */
    lineId: String? = null
) {
    if (grade.isNullOrBlank()) return
    val split = rememberLineSplit(lineId)
    if (split != null) {
        Row(modifier.clip(GradePillShape)) {
            listOf(split.tallGrade, split.shortGrade).forEach { g ->
                val (c, _, d) = gradeArgb(g)
                Text(
                    g.uppercase(), color = if (d) Color.Black.copy(alpha = 0.75f) else Color.White,
                    fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = (if (large) 12 else if (small) 10 else 11).sp,
                    modifier = Modifier.background(if (d) EasyGrade else Color(c.toInt()))
                        .padding(horizontal = if (large) 9.dp else 6.dp, vertical = if (large) 6.dp else 3.dp)
                )
            }
        }
        return
    }
    val (argb, _, dark) = gradeArgb(grade)
    Text(
        grade.uppercase(),
        color = if (dark) Color.Black.copy(alpha = 0.75f) else Color.White,
        fontFamily = Mono, fontWeight = FontWeight.Bold,
        fontSize = (if (large) 12 else if (small) 10 else 11).sp,
        modifier = modifier
            .clip(GradePillShape)
            .background(if (dark) EasyGrade else Color(argb.toInt()))
            .padding(horizontal = if (large) 11.dp else 8.dp, vertical = if (large) 6.dp else 3.dp)
    )
}
