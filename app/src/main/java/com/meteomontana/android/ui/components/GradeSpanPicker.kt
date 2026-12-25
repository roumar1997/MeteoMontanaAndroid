package com.meteomontana.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.GradeSpan
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans

private const val COLUMNS = 6
private val CellShape = RoundedCornerShape(11.dp)

/** Los grados, cada uno con su color: se toca uno, o el primero y el último. Qué queda elegido lo decide [GradeSpan]. */
@Composable
fun GradeSpanPicker(ladder: List<String>, span: GradeSpan, onTap: (String) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GradeSpan.rows(ladder).flatMap { it.chunked(COLUMNS) }.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { g -> Cell(g, span.has(g, ladder), Modifier.weight(1f)) { onTap(g) } }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(
            stringResource(R.string.fl_grade_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp)
        )
    }

@Composable
private fun Cell(grade: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (argb, _, easy) = gradeArgb(grade)
    val own = if (easy) EasyGrade else Color(argb.toInt())
    Box(
        modifier.clip(CellShape)
            .background(if (on) own else if (easy) MaterialTheme.colorScheme.surface else own.copy(alpha = 0.16f))
            .border(1.dp, if (easy) MaterialTheme.colorScheme.outline else own, CellShape)
            .selectable(selected = on, role = Role.Checkbox, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp).padding(vertical = 6.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        FitText(
            grade.uppercase(), if (!on) MaterialTheme.colorScheme.onBackground else if (easy) Color.Black.copy(alpha = 0.8f) else Color.White,
            TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, platformStyle = NoFontPadding)
        )
    }
}
