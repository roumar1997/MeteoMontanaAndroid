import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.baselineprofile)
}

// Sello de compilacion (hora local) que se ensena en Ajustes.
val selloDeCompilacion: String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date())

android {
    namespace = "com.meteomontana.android"
    compileSdk {
        version = release(36)
    }

    signingConfigs {
        create("release") {
            storeFile = file("../meteomontana-release.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "meteomontana"
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    defaultConfig {
        applicationId = "com.meteomontana.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 136
        versionName = "7.5.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // STAGING: los builds de desarrollo (debug) hablan con el backend de
            // staging, NUNCA con producción → no afecta a los testers de Play/App Store.
            // Para depurar contra el PC local, descomenta una de las dos de abajo:
            // 10.0.2.2  = emulador Android → localhost del PC
            // 192.168.0.12 = móvil físico en la misma red que el PC (Ethernet)
            // buildConfigField("String", "API_BASE_URL", "\"http://192.168.0.12:8080/api/\"")
            // Ver datos reales sin hacer un release: `gradlew assembleDebug -PdebugApi=prod`.
            // Por defecto sigue siendo staging; lo que se escriba con -PdebugApi=prod va a PRODUCCIÓN.
            val debugApi = if (project.findProperty("debugApi") == "prod")
                "https://api.climbingteams.com/api/"
            else
                "https://meteomontanaapi-staging.up.railway.app/api/"
            buildConfigField("String", "API_BASE_URL", "\"$debugApi\"")
        }
        // Sello de compilacion: se ve en Ajustes. Sirve para responder de un
        // vistazo "que build tengo instalado", que hoy nos costo media manana.
        applicationVariants.all {
            buildConfigField("String", "BUILD_TIME", "\"" + selloDeCompilacion + "\"")
        }
        release {
            // R8 activado: Compose sin minificar es notablemente más lento (jank).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
            buildConfigField("String", "API_BASE_URL", "\"https://api.climbingteams.com/api/\"")
            // El AAB real SÍ sube el mapping (crashes legibles). Para comprobaciones locales de release
            // (p. ej. compileReleaseArtProfile) se puede apagar con -PskipCrashlyticsMapping=true.
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                mappingFileUploadEnabled = project.findProperty("skipCrashlyticsMapping") != "true"
            }
        }
        // Variantes del perfil base (las crea el plugin baselineprofile a partir de release): firma debug
        // (no necesitan el keystore) y NUNCA suben mapping a Crashlytics.
        configureEach {
            if (name.startsWith("benchmark") || name.startsWith("nonMinified")) {
                configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                    mappingFileUploadEnabled = false
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true   // habilita BuildConfig.API_BASE_URL
    }
    testOptions {
        unitTests {
            // Sin esto, cualquier android.util.Log.* en código bajo test
            // lanza "Method i in android.util.Log not mocked" — los tests
            // JVM puros no cargan el framework Android real. Con esto, las
            // llamadas no mockeadas devuelven su valor por defecto (no-op)
            // en vez de reventar. Hizo falta al añadir registro permanente
            // en SchoolDetailLoader (Álvaro, 2026-08-25).
            isReturnDefaultValues = true
            // Robolectric (capturas de pantalla) necesita los recursos y el manifiesto de la app.
            isIncludeAndroidResources = true
        }
    }
}

// Las variantes del perfil base copian la firma de release al crearse: se cambia aquí, por variante,
// a la firma debug (no necesitan el keystore). El release real no se toca.
androidComponents {
    onVariants { variant ->
        val bt = variant.buildType ?: return@onVariants
        if (bt.startsWith("benchmark") || bt.startsWith("nonMinified")) {
            variant.signingConfig.setConfig(android.signingConfigs.getByName("debug"))
        }
    }
}

dependencies {
    // Módulo shared KMP (domain/model, domain/port, domain/util)
    implementation(project(":shared"))
    implementation(project(":core:navigation"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:map"))
    implementation(project(":core:data"))
    implementation(project(":feature:chat"))

    // Core Android + Compose
    implementation(libs.androidx.browser)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    // Material2: necesario para ModalBottomSheetState (lo usa el BottomSheetNavigator
    // de accompanist; se construye a mano con skipHalfExpanded=true en MainScreen).
    implementation(libs.androidx.compose.material)
    implementation(libs.androidx.compose.material.icons.extended)

    // Haze: difumina el FONDO que pasa por detrás de la barra de pestañas.
    // El Modifier.blur de Compose no sirve aquí — difumina el propio elemento,
    // no lo que hay detrás, y el efecto cristal es justo lo segundo. Apache 2.0.
    // Versión clavada a la 1.5.4 A PROPÓSITO: es la última que funciona con la
    // línea 1.7 de Compose. De la 1.6 en adelante exige Compose 1.8+, que es un
    // salto de dos años con toda la app por revisar.
    implementation(libs.haze)

    // Coroutines
    implementation(libs.coroutines.android)
    implementation(libs.coroutines.play.services)

    // Navigation
    implementation(libs.navigation.compose)
    implementation(libs.accompanist.navigation.material)  // bottomSheet destinations

    // DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Network — Ktor (HTTP client compartido con shared/commonMain)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)

    // Imágenes
    implementation(libs.coil.compose)
    // Instala el perfil base (src/main/baseline-prof.txt) al instalar desde fuera de Play: arranque y listas más fluidos.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    // Leer las coordenadas que la camara guarda dentro de la foto (EXIF).
    implementation(libs.androidx.exifinterface)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.crashlytics)

    // Credential Manager (Google Sign-In moderno)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Location
    implementation(libs.play.services.location)

    // Actualización obligatoria DENTRO de la app (Play In-App Updates):
    // descarga+instala sin ir a la tienda. Solo funciona con instalaciones
    // de Play; si no está disponible cae al botón de tienda del gate.
    implementation(libs.play.app.update)
    implementation(libs.accompanist.permissions)

    // Maps (MapLibre native)
    implementation(libs.maplibre)

    // Cropper de foto de perfil (zoom + rotación + circular)
    implementation(libs.ucrop)
    implementation(libs.androidx.appcompat)  // requerido por uCrop activity

    // kotlinx-serialization (Json) — outbox y deserialización de payloads
    implementation(libs.kotlinx.serialization.json)
    // kotlinx-datetime: el Instant de FilterGymsUseCase (rocódromos, "abierto ahora") aparece en su firma.
    implementation(libs.kotlinx.datetime)

    // Widget "Favoritas hoy" en la pantalla de inicio
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.mediapipe.tasks.vision)

    // Tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    // org.json real para tests unitarios (el de Android es stub en src/test/)
    testImplementation("org.json:json:20240303")
    // Driver JVM de SQLDelight (BD en memoria) para testear el outbox offline.
    testImplementation("app.cash.sqldelight:sqlite-driver:2.0.2")
    testImplementation(libs.sqldelight.android.driver)
    // Capturas de pantalla en JVM (Roborazzi + Robolectric): ver app/src/test/java/.../screenshots
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
