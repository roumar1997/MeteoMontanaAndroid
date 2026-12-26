package com.meteomontana.android

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

import android.content.Context
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.meteomontana.android.ui.AppRoot
import com.meteomontana.android.ui.theme.MeteoMontanaTheme
import com.meteomontana.android.ui.theme.ThemeManager
import com.meteomontana.android.ui.theme.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var themeManager: ThemeManager

    // Deep link en caliente: el push abrió la app con extras → guardamos para que AppRoot
    // los lea y navegue.
    private val pendingDeepLink = mutableStateOf<DeepLinkTarget?>(null)

    // El launcher de permisos DEBE registrarse como campo (antes de STARTED). Si se
    // registra dentro de onCreate y se lanza en línea, la Activity Result API puede
    // tirar IllegalStateException o no mostrar el diálogo → el permiso de
    // notificaciones nunca se concede y NO llega ninguna push (Android 13+).
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Encadenado de permisos: Android solo muestra UN diálogo a la vez;
            // hasta que este no se responde, el de ubicación se descartaba en
            // silencio (había que cerrar y reabrir la app). La puerta avisa a
            // las pantallas de que ya pueden pedir el suyo.
            PermissionsGate.open.value = true
        }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.meteomontana.android.util.AppLanguage.wrap(newBase))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Splash Screen API: pinta fondo papel + montaña al instante en vez de
        // pantalla en blanco mientras la app inicializa. Debe ir antes de super.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (LaunchTarget.isNew(restored = savedInstanceState != null, flags = intent?.flags ?: 0)) consumeIntentExtras(intent)
        // El que aún esperaba (por ejemplo, a iniciar sesión) sí se conserva.
        else savedInstanceState?.getString(PENDING_TYPE)?.let { pendingDeepLink.value = DeepLinkTarget(it, savedInstanceState.getString(PENDING_ID)) }
        requestNotificationPermissionIfNeeded()

        setContent {
            val mode by themeManager.mode.collectAsStateWithLifecycle()
            val system = isSystemInDarkTheme()
            val isDark = when (mode) {
                ThemeMode.DARK   -> true
                ThemeMode.LIGHT  -> false
                ThemeMode.SYSTEM -> system
            }
            // Barras del sistema con el tema DE LA APP (no el del sistema): con la app
            // en oscuro y el sistema en claro los iconos salían oscuros sobre fondo oscuro.
            androidx.compose.runtime.DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = androidx.activity.SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
                    ) { isDark },
                    navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
                    ) { isDark }
                )
                onDispose {}
            }
            MeteoMontanaTheme(darkTheme = isDark) {
                // El armazón envuelve TODA la app: la barra de pestañas necesita
                // leer el contenido que tiene detrás, y para eso los dos tienen
                // que colgar del mismo sitio.
                //
                // CRISTAL fijo — elegido por Rodrigo tras comparar los tres
                // tratamientos en el móvil, sobre la lista de escuelas y sobre
                // el radar. El selector de Ajustes existía solo para esa
                // decisión y ya no está: una app no le pregunta a su usuario
                // cómo quiere que se dibuje.
                //
                // En móviles sin desenfoque (Android 11 o anterior) baja a
                // sólido él solo — ver ChromeTreatment.paraApi.
                com.meteomontana.android.ui.components.CumbreChromeHost(
                    deseado = com.meteomontana.android.ui.theme.ChromeTreatment.CRISTAL
                ) {
                    // testTag → resourceId: el generador del perfil base (UiAutomator) encuentra las tarjetas por id. Sin efecto visual.
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }
                    ) {
                        AppRoot(deepLink = pendingDeepLink.value, onDeepLinkConsumed = { pendingDeepLink.value = null })
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingDeepLink.value?.let { outState.putString(PENDING_TYPE, it.targetType); outState.putString(PENDING_ID, it.targetId) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntentExtras(intent)
    }

    private fun consumeIntentExtras(intent: Intent?) {
        // App Link compartido: https://.../s/e/{escuela} o /s/v/{escuela}/{via}.
        intent?.data?.let { uri ->
            // El parseo vive en DeepLinkParser (puro, testeado). Todo /s/... se
            // consume aquí (data=null) para no re-navegar en recreaciones.
            if (uri.pathSegments.firstOrNull() == "s") {
                DeepLinkParser.parse(uri.pathSegments) { uri.getQueryParameter(it) }?.let { parsed ->
                    parsed.meetupInviteId?.let { id ->
                        com.meteomontana.android.domain.usecase.meetups.PendingMeetupInvite
                            .set(id, parsed.meetupInviteToken)
                    }
                    pendingDeepLink.value = parsed.target
                }
                intent.data = null   // no re-navegar en recreaciones
                return
            }
        }
        val type = intent?.getStringExtra("targetType") ?: return
        val id = intent.getStringExtra("targetId")
        pendingDeepLink.value = DeepLinkTarget(type, id)
        // Borramos los extras YA usados: al girar el móvil el sistema recrea la
        // Activity y onCreate vuelve a leer este mismo intent → re-navegaría al
        // deep-link viejo (p.ej. abría "Solicitudes" en cada rotación). Sin extras
        // ya no se re-dispara.
        intent.removeExtra("targetType")
        intent.removeExtra("targetId")
        setIntent(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                this, "android.permission.POST_NOTIFICATIONS"
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch("android.permission.POST_NOTIFICATIONS")
            } else {
                PermissionsGate.open.value = true
            }
        } else {
            PermissionsGate.open.value = true
        }
    }

    private companion object {
        const val PENDING_TYPE = "pendingTargetType"
        const val PENDING_ID = "pendingTargetId"
    }
}

/**
 * Puerta del encadenado de permisos: se abre cuando el diálogo de
 * notificaciones ya está respondido (o no aplica) → entonces las pantallas
 * pueden pedir ubicación sin que Android lo descarte.
 */
object PermissionsGate {
    val open = kotlinx.coroutines.flow.MutableStateFlow(false)
}

data class DeepLinkTarget(val targetType: String, val targetId: String?)
