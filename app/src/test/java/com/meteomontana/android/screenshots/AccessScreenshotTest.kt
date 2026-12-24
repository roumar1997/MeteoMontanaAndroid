package com.meteomontana.android.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.ui.onboarding.OnboardingOverlay
import com.meteomontana.android.ui.screens.login.LoginContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lo primero que se ve: entrar y la bienvenida. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class AccessScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun login() = rule.captureVariants("access", "login") {
        Box(Modifier.height(740.dp)) { LoginContent(AuthManager.AuthState.Error("No se ha podido entrar. Prueba otra vez."), {}, {}) }
    }

    @Test fun welcome() = rule.captureVariants("access", "welcome") {
        com.meteomontana.android.ui.guide.ProvideGuides { Box(Modifier.height(740.dp)) { OnboardingOverlay {} } }
    }
}
