import SwiftUI
import FirebaseCore
import FirebaseMessaging
import GoogleSignIn
import Shared

// ⚠️ Escrito sin Mac (Fase C). Validar firmas generadas por SKIE al primer
// build en Xcode (Fase E): nombres de métodos async, tipos opcionales boxed
// (KotlinDouble?), y la exposición del `operator fun invoke`.

/// AppDelegate solo para configurar Firebase en didFinishLaunching, que corre
/// GARANTIZADO antes de que SwiftUI cree la primera escena y sus @StateObject.
/// Antes FirebaseApp.configure() vivía en el init() de la App, pero en builds
/// Release (y en iOS 26 beta) el @StateObject `session = SessionStore()` se
/// creaba ANTES de ese init → SessionStore.init llamaba a Auth.auth() con
/// Firebase sin configurar → EXC_BREAKPOINT (crash al abrir). Este es el patrón
/// oficial de Firebase para SwiftUI.
class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        FirebaseApp.configure()
        // Diagnóstico real de cuelgues del hilo principal (MetricKit →
        // Crashlytics) — caza de los watchdog 0x8BADF00D con stacks de verdad.
        HangReporter.shared.start()
        // El delegate de notificaciones va AQUÍ, no en el .onAppear de
        // SwiftUI: si no, se pierde el toque a una notificación cuando la app
        // estaba cerrada del todo (ver PushManager.setDelegate).
        PushManager.shared.setDelegate()
        return true
    }

    /// Con FirebaseAppDelegateProxyEnabled=false (swizzling off), Firebase NO
    /// captura solo el token de APNs: hay que pasárselo a mano. Sin esto,
    /// Messaging nunca genera el token FCM → la app no se registra en el
    /// backend → cero notificaciones en iOS (bug cazado el 2026-07-03).
    func application(_ application: UIApplication,
                     didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Messaging.messaging().apnsToken = deviceToken
    }

    func application(_ application: UIApplication,
                     didFailToRegisterForRemoteNotificationsWithError error: Error) {
        print("APNs registration failed: \(error.localizedDescription)")
    }
}

@main
struct MeteoMontanaApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var session = SessionStore()
    /// Conversación del asistente: vive aquí para sobrevivir a cerrar el chat y a abrir
    /// una escuela o piedra desde él.
    @StateObject private var assistant = AssistantViewModel()
    /// Idioma elegido en la app: al cambiarlo se reconstruye el árbol de vistas.
    @StateObject private var language = LanguageManager.shared
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            // RootView hace de gate: sin sesión → LoginView, con sesión →
            // MainTabView (igual que AppRoot.kt en Android).
            RootView()
                // Teclado: se oculta al hacer scroll en cualquier lista o formulario de la app.
                .scrollDismissesKeyboard(.interactively)
                .environmentObject(session)
                .environmentObject(assistant)
                // La conversación del asistente es de una cuenta: se recupera al entrar y se borra al salir.
                .onChange(of: session.user?.uid, initial: true) { _, uid in assistant.attachSession(uid: uid) }
                .environment(\.locale, language.locale)
                .id(language.choice)
                // Enlaces compartidos (Universal Links /s/...) o, si no es
                // nuestro, el callback del navegador tras el login de Google.
                .onOpenURL { url in
                    if !ShareLinkRouter.shared.handle(url) {
                        GIDSignIn.sharedInstance.handle(url)
                    }
                }
                // Lo apuntado sin red sale al arrancar y cada vez que vuelve la conexión.
                .onAppear { ContributionOutboxFlusher.start() }
                // Refresca las escuelas guardadas offline (datos al día, sin
                // tener que pulsar "descargar" de nuevo).
                .task { try? await AppDependencies.shared.container.syncSavedSchools() }
                // Push (APNs/FCM): no-op hasta activarlo (PushManager.enabled).
                .onAppear {
                    PushManager.shared.registerIfEnabled()
                    // Fuerza el modo claro/oscuro en las ventanas (también sheets).
                    ThemeManager.shared.applyToWindows()
                }
        }
        .onChange(of: scenePhase) { phase in
            // Al volver a primer plano suele haber vuelto también la conexión.
            if phase == .active {
                assistant.refreshAccess()
                ContributionOutboxFlusher.flush()
                Task { try? await AppDependencies.shared.container.syncSavedSchools() }
                ThemeManager.shared.applyToWindows()
            }
        }
    }
}
