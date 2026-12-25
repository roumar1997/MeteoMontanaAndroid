import Shared
import SwiftUI
import XCTest
@testable import MeteoMontana

/// Pinta una vista en una ventana, espera a que llegue lo suyo y la guarda en `/tmp/cumbre-shots`.
@MainActor
enum Shots {
    private static let folder = URL(fileURLWithPath: "/tmp/cumbre-shots")

    static func shoot<V: View>(_ name: String, wait: TimeInterval = 1, dark: Bool = false, @ViewBuilder _ view: () -> V) async throws {
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.overrideUserInterfaceStyle = dark ? .dark : .light
        window.rootViewController = UIHostingController(rootView: view().environment(\.colorScheme, dark ? .dark : .light))
        window.makeKeyAndVisible()
        try await Task.sleep(nanoseconds: UInt64(wait * 1_000_000_000))
        let image = UIGraphicsImageRenderer(bounds: window.bounds).image { _ in window.drawHierarchy(in: window.bounds, afterScreenUpdates: true) }
        try image.pngData()?.write(to: folder.appendingPathComponent("\(name).png"))
        window.isHidden = true
    }
}

/// Fotos de las pantallas en el simulador, para comparar con Android sin un Mac. No comprueba nada: el CI sube las
/// imágenes de `/tmp/cumbre-shots`.
@MainActor
final class ScreenShots: XCTestCase {
    private func shoot<V: View>(_ name: String, wait: TimeInterval = 1, dark: Bool = false, @ViewBuilder _ view: () -> V) async throws {
        try await Shots.shoot(name, wait: wait, dark: dark, view)
    }

    func testPieces() async throws {
        for dark in [false, true] {
            try await shoot(dark ? "pieces-dark" : "pieces", dark: dark) { PiecesSample() }
        }
    }

    /// Con el catálogo de pruebas de verdad: tarda en llegar.
    func testSchools() async throws {
        for dark in [false, true] {
            try await shoot(dark ? "schools-dark" : "schools", wait: 25, dark: dark) { SchoolListView().environmentObject(AssistantViewModel()) }
        }
    }

    /// Las imágenes de compartir con una escuela de verdad del servidor de pruebas.
    func testShare() async throws {
        for (name, what) in [("share-map", ShareSample.What.stone(.map)), ("share-photo", .stone(.photo)), ("share-classic", .stone(.classic)), ("share-line", .line), ("share-school", .school)] {
            try await shoot(name, wait: 14) { ShareSample(what: what) }
        }
    }

    func testTray() async throws { try await shoot("tray", wait: 10) { TraySample() } }
}

private struct PiecesSample: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            FloatingHeader {
                FloatingHeaderIcon(icon: "person.2", label: "a") {}
                FloatingHeaderIcon(icon: "bell", label: "b", badge: 12) {}
                FloatingAction(label: L("bar_contribute"), icon: "camera", mono: true) {}
            }
            FloatingSegmented(segments: [FloatingSegment(0, L("explore_tab_schools")), FloatingSegment(1, L("fl_tab_lines")), FloatingSegment(2, L("fl_tab_gyms"))], selected: 0) { _ in }
            HStack { FloatingRoundButton(icon: "slider.horizontal.3", label: "f", count: 2) {}; FloatingPill("HOY", active: true, trailing: "chevron.down", mono: true) {} }
            HStack { ForEach(["5c", "6a+", "6c", "7a", "7c", "8a"], id: \.self) { GradePill(grade: $0) } }
            HStack { ForEach([90, 74, 60, 45, 20], id: \.self) { s in Image(uiImage: PinImages.paint(PinKey.school(s, wet: s == 45, selected: s == 74, label: "La Pedriza")) ?? UIImage()) } }
            SheetAction(icon: "bell", label: "Notificaciones", detail: "3 nuevas") {}
            FlowLayoutView(spacing: 6) { ChoicePill("Granito", true) {}; ChoicePill("Caliza", false) {} }
            GradeRangeBar(colors: ["5c", "6a", "6b", "6c", "7a", "7b", "8a"].map { GradeColor.chip($0) }, from: 1, to: 4) { _, _ in }
            SheetField("Buscar escuela", text: .constant(""))
            WideButton("Ver 16 escuelas") {}
            WideButton("Borrar", look: .danger) {}
            FloatingMiniBar(title: "16 escuelas", subtitle: "La mejor: Zarzalejo · 93") {}
            MainTabBar(selected: .schools) { _ in }
        }
        .padding(12).frame(maxHeight: .infinity).background(Cumbre.paper)
    }
}

private struct TraySample: View {
    @StateObject private var tray = MapTrayState()
    @StateObject private var map = PinMapState()
    var body: some View {
        MapTrayScaffold(state: tray) { insets in
            PinMap(pins: [MapPin(id: "a", lat: 40.54, lon: -4.17, image: PinKey.school(93, wet: false, selected: false))],
                   paint: PinImages.paint, state: map, padding: PinMapPadding(top: insets.top, bottom: insets.bottom)) { _ in }
        } mapControls: { _ in
            FloatingMapControls(controls: [MapControl(icon: "arrow.up.left.and.arrow.down.right", label: "x") {}])
        } header: {
            FloatingHeader { FloatingHeaderIcon(icon: "person.2", label: "a") {} }
        } controls: {
            FloatingSegmented(segments: [FloatingSegment(0, "Escuelas"), FloatingSegment(1, "Vías")], selected: 0) { _ in }
        } miniBar: {
            FloatingMiniBar(title: "a", subtitle: "b") {}
        } rows: {
            FloatingCountPill(label: "16 escuelas", highlighted: false) {}
            ForEach(0..<8, id: \.self) { i in Text("Tarjeta \(i)").frame(maxWidth: .infinity, minHeight: 90).floatingCard().padding(.horizontal, 12).padding(.top, 10) }
        }
    }
}

private struct ShareSample: View {
    enum What { case stone(ShareLook), line, school }
    let what: What
    @State private var school: School?
    @State private var block: Block?
    @State private var forecast: Forecast?

    var body: some View {
        Group {
            if let school, let block {
                switch what {
                case .stone(let look): StoneSharePage(item(block, nil, school), look: look) {}
                case .line: StoneSharePage(item(block, block.lines.first, school)) {}
                case .school: SchoolSharePage(school: school, forecast: forecast) {}
                }
            } else { ProgressView() }
        }
        .task {
            let c = AppDependencies.shared.container
            forecast = try? await c.getForecast.invoke(schoolId: "zarzalejo")
            block = (try? await c.getBlocks.invoke(schoolId: "zarzalejo"))?.first { $0.lines.count > 1 && $0.stoneFaces.first?.photo != nil }
            school = try? await c.getSchoolById.invoke(id: "zarzalejo")
        }
    }

    private func item(_ b: Block, _ line: BlockLine?, _ s: School) -> StoneToShare {
        StoneToShare(block: b, line: line, school: s.name, sector: nil, sender: .other(nil))
    }
}
