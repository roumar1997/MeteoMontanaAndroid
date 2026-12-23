package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.floatingBar
import com.meteomontana.android.ui.components.rememberKeyboardDismisser
import com.meteomontana.android.ui.theme.Sans

/** Buscador flotante: misma altura que los botones redondos que lleva al lado. [onPage]: sin mapa detrás, en papel y sin sombra. */
@Composable
fun FloatingSearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onPage: Boolean = false) {
    val closeKeyboard = rememberKeyboardDismisser()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = TextStyle(fontFamily = Sans, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
    val surface = if (onPage) modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface) else modifier.floatingBar()
    Row(
        surface.defaultMinSize(minHeight = Floating.ControlHeight).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(CumbreIcons.Search, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
        BasicTextField(
            value, onChange, Modifier.weight(1f).padding(vertical = 9.dp), singleLine = true, textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { closeKeyboard() }),
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text(placeholder, style = style, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
            }
        )
        if (value.isEmpty()) Spacer(Modifier.size(6.dp))
        else IconButton(onClick = { onChange("") }, modifier = Modifier.size(Floating.ControlHeight)) {
            Icon(CumbreIcons.Close, stringResource(com.meteomontana.android.core.ui.R.string.common_close), Modifier.size(18.dp), tint = muted)
        }
    }
}
