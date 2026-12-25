import Shared
import SwiftUI
import XCTest
@testable import MeteoMontana

/// Fotos de las pantallas que se ven sin sesión, con datos del servidor de pruebas. Como `ScreenShots`, no comprueba nada.
@MainActor
final class AppShots: XCTestCase {
    override func setUp() async throws { UserDefaults.standard.set(false, forKey: "guides_enabled") }

    func testSchool() async throws {
        try await shoot("app-school", wait: 25) { Loaded { SchoolDetailView(school: $0.school) } }
        try await shoot("app-guide", wait: 20) { Loaded { GuideSample(school: $0.school) } }
        try await shoot("app-day", wait: 12) { Loaded { DayDetailView(forecast: $0.forecast, place: $0.school.name, start: 0) } }
    }

    func testStone() async throws {
        try await shoot("app-stone", wait: 15) { Loaded { StonePage(block: $0.block, school: $0.school.name, rock: $0.school.rockType) } }
        try await shoot("app-stone-dark", wait: 15, dark: true) { Loaded { StonePage(block: $0.block, school: $0.school.name, rock: $0.school.rockType) } }
        try await shoot("app-edit", wait: 15) { Loaded { EditStonePage(block: $0.block, line: nil, onClose: {}, onSent: { _ in }) } }
        try await shoot("app-propose", wait: 3) { ProposeChooseSheet(schoolId: "prueba") { _ in } }
        try await shoot("app-fix", wait: 12) { Loaded { FixSheet(block: $0.block, onMove: {}, onLines: {}, onName: {}) } }
    }

    func testWeather() async throws { try await shoot("app-weather", wait: 25) { WeatherRadarTab() } }

    func testGym() async throws {
        try await shoot("app-gym", wait: 12) { GymDetailView(gymId: 236) }
        try await shoot("app-workout", wait: 6) { WorkoutPage() }
    }

    func testOthers() async throws {
        try await shoot("app-feed", wait: 14) { FeedView() }
        try await shoot("app-meetups", wait: 14) { MeetupsView() }
        try await shoot("app-settings", wait: 5) { ProfileSettingsView() }
        try await shoot("app-login", wait: 3) { LoginView() }
    }

    private func shoot<V: View>(_ name: String, wait: TimeInterval, dark: Bool = false, @ViewBuilder _ view: () -> V) async throws {
        try await Shots.shoot(name, wait: wait, dark: dark) { view().environmentObject(AssistantViewModel()).environmentObject(SessionStore()) }
    }
}

private struct SchoolSample { let school: School, block: Block, forecast: Forecast }

/// Zarzalejo, su piedra con más de una línea y su previsión.
private struct Loaded<Content: View>: View {
    @ViewBuilder let content: (SchoolSample) -> Content
    @State private var sample: SchoolSample?

    var body: some View {
        Group { if let sample { content(sample) } else { ProgressView() } }
            .task {
                let c = AppDependencies.shared.container
                guard let school = try? await c.getSchoolById.invoke(id: "zarzalejo"), let forecast = try? await c.getForecast.invoke(schoolId: "zarzalejo"),
                      let block = (try? await c.getBlocks.invoke(schoolId: "zarzalejo"))?.first(where: { $0.lines.count > 1 && $0.stoneFaces.first?.photo != nil })
                else { return }
                sample = SchoolSample(school: school, block: block, forecast: forecast)
            }
    }
}

private struct GuideSample: View {
    let school: School
    @StateObject private var model = SchoolBlocksExplorerModel()
    var body: some View {
        ScrollView {
            GuidePage(school: school, model: model, hours: { _ in nil },
                      actions: GuideActions(onOpen: { _, _ in }, onShowOnMap: { _ in }, onDirections: { _ in }, onGrade: {}, onTick: { _ in }, onProject: { _ in }))
        }
        .background(Cumbre.paper)
    }
}
