package com.meteomontana.android.ui.screens.submissions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.SearchText
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans

/**
 * Un dato que se elige de los que ya hay en el catálogo, para que no haya tres formas de escribir lo mismo. Si falta,
 * se escribe en el buscador y se usa tal cual ([free]).
 */
@Composable
internal fun CatalogField(value: String, options: List<String>, hint: String, onChange: (String) -> Unit, free: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button) { open = true }
            .defaultMinSize(minHeight = 46.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            value.ifBlank { hint }, Modifier.weight(1f),
            color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = Sans, fontSize = 15.sp)
        )
        Icon(CumbreIcons.ChevronDown, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) CatalogSheet(hint, value, options, free, onDismiss = { open = false }) { onChange(it); open = false }
}

@Composable
private fun CatalogSheet(title: String, value: String, options: List<String>, free: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val typed = query.trim()
    val shown = remember(typed, options) { SearchText.normalize(typed).let { q -> options.filter { q in SearchText.normalize(it) } } }
    FloatingSheet(title, onDismiss) {
        if (free || options.size > MANY) FloatingSearchField(query, { query = it }, stringResource(if (free) R.string.sb_search_or_write else R.string.sb_search), Modifier.fillMaxWidth(), onPage = true)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = if (options.size > MANY) (LocalConfiguration.current.screenHeightDp / 2).dp else 0.dp)) {
            // Lo escrito a mano va lo primero: con la lista larga quedaría debajo del teclado.
            if (free && typed.isNotEmpty() && options.none { it.equals(typed, ignoreCase = true) }) OptionRow(stringResource(R.string.sb_use_typed, typed), false) { onPick(typed) }
            shown.forEachIndexed { i, option ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                OptionRow(option, option == value) { onPick(option) }
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 15.sp))
    if (selected) Icon(CumbreIcons.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
}

private const val MANY = 8
