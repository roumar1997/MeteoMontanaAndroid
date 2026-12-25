package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.theme.Sans

/** Campo de texto en píldora, como todos los de las hojas. [properName]: un nombre propio, que el corrector no debe tocar. */
@Composable
fun SheetField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, maxLines: Int = 1, onCard: Boolean = false, properName: Boolean = false,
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
        CumbreTextField(value, onChange, hint, style, Modifier.weight(1f).padding(vertical = 10.dp), maxLines, keyboardOptions = KeyboardOptions(autoCorrectEnabled = if (properName) false else null))
        trailing?.invoke()
    }
}
