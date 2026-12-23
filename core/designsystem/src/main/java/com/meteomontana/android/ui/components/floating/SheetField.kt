package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.theme.Sans

/** Campo de texto en píldora, como todos los de las hojas. */
@Composable
fun SheetField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, maxLines: Int = 1, onCard: Boolean = false,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val style = TextStyle(fontFamily = Sans, fontSize = 15.sp, color = ink)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (onCard) floatingCardColor() else MaterialTheme.colorScheme.surface)
            .defaultMinSize(minHeight = 46.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leading?.invoke()
        BasicTextField(
            value, onChange, Modifier.weight(1f).padding(vertical = 10.dp), textStyle = style, singleLine = maxLines == 1, maxLines = maxLines, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
        ) { field ->
            Box { if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style.copy(color = Color.Unspecified)); field() }
        }
        trailing?.invoke()
    }
}
