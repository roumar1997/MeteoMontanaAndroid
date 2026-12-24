package com.meteomontana.android.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.EmptyState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Controles comunes: píldoras de elegir y pantalla vacía. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class ControlsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun chips() = rule.captureVariants("controls", "chips") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoicePill("Cerca", selected = true, onClick = {})
            ChoicePill("Granito", selected = false, onClick = {})
            ChoicePill("Boulder", selected = false, onClick = {})
        }
    }

    @Test fun emptyState() = rule.captureVariants("controls", "emptyState") {
        EmptyState(
            icon = Icons.Outlined.Search, title = "Sin resultados",
            message = "Prueba con otro grado o amplía la distancia para ver más escuelas.",
            actionLabel = "Quitar filtros", onAction = {}
        )
    }
}
