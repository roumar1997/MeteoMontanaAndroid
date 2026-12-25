import SwiftUI
import Shared

/// Portada del panel de admin: cuadraditos llamativos con los números que importan, agrupados por para qué sirven,
/// todo en una sola pantalla con scroll vertical (Álvaro, 2026-10-18: «cuadraditos en los que poder ver las cosas, la
/// gente que ha entrado hoy, 30 días, 3 meses… y que yo haga scroll hacia abajo»). Tocar un cuadradito abre su sección.
struct AdminHome: View {
    @ObservedObject var vm: AdminViewModel
    let openTab: (AdminTab) -> Void
    @State private var health: AdminHealth?
    /// Pantallas propias de los cuadraditos (empujadas en la pila) y hojas de «quién entró» / propuestas pasadas.
    @State private var dest: Dest?
    @State private var showDaily = false
    @State private var historyStatus: String?

    enum Dest: Hashable { case users(AdminUsersMode), notes, maintenance, myTitle, gyms }
    @ObservedObject private var featureFlags = FeatureFlagsModel.shared

    private let columns = [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                header("Revisar")
                grid {
                    let pending = vm.submissions.count + vm.contributions.count
                    tile(value: "\(pending)", label: "Propuestas", note: "por aprobar", hot: pending > 0) { openTab(.propuestas) }
                    tile(symbol: "flag", label: "Denuncias", note: "contenido y personas") { openTab(.denuncias) }
                    tile(symbol: "text.bubble", label: "Sugerencias", note: "lo que cuentan los usuarios") { openTab(.sugerencias) }
                    if featureFlags.flags.isGymsEnabled {
                        tile(symbol: "building.2", label: "Rocódromos", note: "reportes y fichas") { dest = .gyms }
                    }
                }

                header("Usuarios")
                grid {
                    if let s = vm.stats {
                        tile(value: "\(s.dailyActiveUsers)", label: "Hoy", note: "usuarios distintos", accent: true) { dest = .users(.active(days: 1)) }
                        tile(value: "\(s.weeklyActiveUsers)", label: "7 días", note: "usuarios distintos", accent: true) { dest = .users(.active(days: 7)) }
                        tile(value: "\(s.monthlyActiveUsers)", label: "30 días", note: "usuarios distintos", accent: true) { dest = .users(.active(days: 30)) }
                        tile(value: "\(s.quarterlyActiveUsers)", label: "3 meses", note: "usuarios distintos", accent: true) { dest = .users(.active(days: 90)) }
                        tile(value: "\(s.dailyOpensTotal)", label: "Entradas por día", note: "\(s.dailyOpensTotal) aperturas hoy · quién entró") { showDaily = true }
                        tile(value: "\(s.totalUsers)", label: "Todos los usuarios", note: "del primero al último · \(s.totalAdmins) admins") { dest = .users(.all) }
                    } else {
                        loadingTile
                    }
                }

                header("Contenido")
                grid {
                    if let s = vm.stats {
                        tile(value: "\(s.totalSchools)", label: "Escuelas", note: "editar, restricciones") { openTab(.gestionar) }
                        tile(value: "\(s.totalNotes)", label: "Notas", note: "de los usuarios") { dest = .notes }
                        tile(value: "\(s.submissionsApproved)", label: "Aprobadas", note: "propuestas pasadas") { historyStatus = "APPROVED" }
                        tile(value: "\(s.submissionsRejected)", label: "Rechazadas", note: "propuestas pasadas") { historyStatus = "REJECTED" }
                    } else {
                        tile(symbol: "map", label: "Escuelas", note: "editar, restricciones") { openTab(.gestionar) }
                    }
                    tile(symbol: "clock.arrow.circlepath", label: "Historial", note: "cambios, con restaurar") { openTab(.historial) }
                    tile(symbol: "person.2", label: "Aportaciones", note: "y confianza") { openTab(.aportaciones) }
                }

                header("Servidor")
                grid {
                    if let h = health {
                        tile(value: "\(h.errors24h)", label: "Errores 24 h", note: h.errors24h == 0 ? "todo bien" : "toca para ver cuáles",
                             hot: h.errors24h > 0) { openTab(.salud) }
                        tile(value: uptime(Int(h.uptimeMinutes)), label: "API arriba", note: "desde el último despliegue")
                        if h.assistantDailyLimit > 0 {
                            tile(value: "\(h.assistantUsedToday)/\(h.assistantDailyLimit)", label: "Asistente hoy", note: "preguntas gastadas",
                                 hot: Double(h.assistantUsedToday) / Double(h.assistantDailyLimit) >= 0.8)
                        }
                    } else {
                        tile(symbol: "heart.text.square", label: "Salud", note: "errores, usuarios, asistente") { openTab(.salud) }
                    }
                    tile(symbol: "wrench.and.screwdriver", label: "Mantenimiento", note: "tareas puntuales") { dest = .maintenance }
                    tile(symbol: "list.bullet.rectangle", label: "Actividad", note: "lo que han hecho los admins") { openTab(.actividad) }
                }

                header("Comunicar")
                grid {
                    tile(symbol: "bell", label: "Notificaciones", note: "avisar a los usuarios") { openTab(.push) }
                }

                // Lo mismo que le pones a otros desde su perfil, pero para ti (Álvaro, 2026-10-19).
                header("Tú")
                grid {
                    tile(symbol: "sparkles", label: "Mi título y efecto", note: "título especial, hadas o dragones") { dest = .myTitle }
                }
            }
            .padding(.horizontal, 16).padding(.bottom, 40)
        }
        .refreshable { await load() }
        .task { await load() }
        .navigationDestination(item: $dest) { d in
            switch d {
            case .users(let mode): AdminUsersScreen(mode: mode)
            case .notes: AdminNotesScreen()
            case .maintenance: AdminMaintenanceScreen()
            case .myTitle: AdminMyTitleScreen()
            case .gyms: AdminGymsView()
            }
        }
        .sheet(isPresented: $showDaily) { DailyActivityView() }
        .sheet(isPresented: Binding(get: { historyStatus != nil }, set: { if !$0 { historyStatus = nil } })) {
            if let status = historyStatus { SubmissionsHistoryView(status: status) }
        }
    }

    private func load() async {
        await vm.loadStats()
        health = try? await AppDependencies.shared.container.getAdminHealth.invoke()
    }

    private func uptime(_ minutes: Int) -> String {
        minutes >= 1440 ? "\(minutes / 1440) d" : minutes >= 60 ? "\(minutes / 60) h" : "\(minutes) min"
    }

    // MARK: - Piezas

    private func header(_ title: String) -> some View {
        Text(title).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.ink2).padding(.top, 22).padding(.bottom, 8)
    }

    private func grid<C: View>(@ViewBuilder _ content: () -> C) -> some View {
        LazyVGrid(columns: columns, spacing: 10) { content() }
    }

    private var loadingTile: some View {
        ProgressView().frame(maxWidth: .infinity, minHeight: 92)
            .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: Floating.cardRadius))
    }

    /// Un cuadradito: número grande (o un icono), nombre en mayúsculas y una línea de pista. `hot` = pide atención
    /// (terracota); `accent` = actividad de usuarios (fondo cálido).
    private func tile(value: String? = nil, symbol: String? = nil, label: String, note: String, hot: Bool = false,
                      accent: Bool = false, action: (() -> Void)? = nil) -> some View {
        Button { action?() } label: {
            VStack(alignment: .leading, spacing: 4) {
                if let value {
                    Text(value).font(Cumbre.serif(30, .bold)).foregroundStyle(hot ? .white : (accent ? Cumbre.terra : Cumbre.ink))
                        .lineLimit(1).minimumScaleFactor(0.6)
                } else if let symbol {
                    Image(systemName: symbol).font(.system(size: 26, weight: .regular)).foregroundStyle(Cumbre.terra).frame(height: 36, alignment: .leading)
                }
                Text(label).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(hot ? .white : Cumbre.ink)
                Text(note).font(.system(size: 11)).foregroundStyle(hot ? Color.white.opacity(0.85) : Cumbre.ink2).lineLimit(2)
            }
            .frame(maxWidth: .infinity, minHeight: 92, alignment: .leading)
            .padding(12)
            .background(hot ? Cumbre.terraFill : (accent ? Cumbre.softTerra : Cumbre.cardBg), in: RoundedRectangle(cornerRadius: Floating.cardRadius))
            .overlay(RoundedRectangle(cornerRadius: Floating.cardRadius).stroke(hot ? Cumbre.terraFill : (accent ? Cumbre.terra.opacity(0.5) : Cumbre.rule), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .allowsHitTesting(action != nil)
    }
}


/// Tu propio título especial y efecto (hadas, dragones): la misma tarjeta que en el perfil de otra persona.
struct AdminMyTitleScreen: View {
    var body: some View {
        ScrollView {
            if let uid = AuthBridge().currentUid() {
                SpecialTitleAdminCard(uid: uid)
                    .padding(12)
                    .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: Floating.cardRadius))
                    .overlay(RoundedRectangle(cornerRadius: Floating.cardRadius).stroke(Cumbre.rule, lineWidth: 1))
                    .padding(16)
            } else {
                Text("Inicia sesión para cambiar tu título.").foregroundStyle(Cumbre.ink3).padding(24)
            }
        }
        .background(Cumbre.bg.ignoresSafeArea())
        .navigationTitle("Mi título y efecto")
        .navigationBarTitleDisplayMode(.inline)
    }
}
