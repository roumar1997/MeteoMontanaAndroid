package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay

/** Lo que se espera a la pantalla antes de dar por bueno que no ha querido lo escrito (por ejemplo, porque no cabe). */
private const val CATCH_UP_MS = 400L

/**
 * Lo que se ve en un campo mientras se escribe. Si la pantalla va por detrás (está recalculando una lista o el mapa), devuelve un
 * texto de hace dos letras: ese no se pinta, porque borraría lo recién escrito («sputnik» acababa en «spuikt»).
 */
class TypedText(initial: String) {
    var field by mutableStateOf(atEnd(initial))
        private set
    private val earlier = mutableListOf<String>()

    /** Apunta lo tecleado y dice si ha cambiado el texto (y no solo el cursor). */
    fun type(new: TextFieldValue): Boolean {
        val changed = new.text != field.text
        if (changed) earlier += field.text
        field = new
        return changed
    }

    /** ¿[value] es algo que ya se ha dejado atrás al escribir? */
    fun isBehind(value: String): Boolean = value != field.text && value in earlier

    /** Manda [value]: la pantalla está al día o ha cambiado el texto ella (una mención, borrar). El cursor va al final. */
    fun follow(value: String) {
        if (field.text != value) field = atEnd(value)
        earlier.clear()
    }

    private companion object {
        fun atEnd(text: String) = TextFieldValue(text, TextRange(text.length))
    }
}

/** El campo de texto de toda la app, sin adornos: no pierde letras aunque la pantalla vaya lenta. */
@Composable
fun CumbreTextField(
    value: String, onChange: (String) -> Unit, hint: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1,
    cursor: Color = MaterialTheme.colorScheme.primary, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val typed = remember { TypedText(value) }
    LaunchedEffect(value, typed.field.text) {
        if (typed.isBehind(value)) delay(CATCH_UP_MS)
        typed.follow(value)
    }
    BasicTextField(
        typed.field, { if (typed.type(it)) onChange(it.text) }, modifier, textStyle = style, singleLine = maxLines == 1, maxLines = maxLines,
        cursorBrush = SolidColor(cursor), keyboardOptions = keyboardOptions, keyboardActions = keyboardActions
    ) { field ->
        Box {
            if (typed.field.text.isEmpty()) {
                Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            }
            field()
        }
    }
}
