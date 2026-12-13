import SwiftUI
import Shared
import CoreLocation

// Proponer escuela nueva — espejo de SubmitSchoolScreen.kt de Android.
// Campos de texto + pegar coordenadas de Google Maps (parser tolerante).
// Las coordenadas se pegan, salen del GPS o se eligen en el mapa (MapPointPicker).

@MainActor
final class SubmitSchoolViewModel: ObservableObject {
    @Published var name = ""
    /// País elegido (ISO alfa-2). España por defecto: es de donde son todas las
    /// escuelas de hoy.
    @Published var country = "ES"
    @Published var region = ""
    /// Estilos marcados (Vía / Bloque) — una escuela puede tener ambos a la
    /// vez (ej. La Pedriza). Se envían unidos por coma; el backend ya sabe
    /// interpretarlo así (GetSchoolsUseCase.hasStyle).
    @Published var selectedStyles: Set<String> = []
    @Published var rockType = ""
    @Published var lat = ""
    @Published var lon = ""
    @Published var coordsError = false
    @Published var location = ""
    @Published var notes = ""
    @Published var saving = false
    @Published var errorText: String?
    @Published var done = false

    // Valores existentes del catálogo para los desplegables (evita erratas).
    /// Países abiertos, con sus regiones. Vienen del SERVIDOR, no de las
    /// escuelas existentes: si se dedujeran de ellas, el primer país que se
    /// abre tendría el desplegable vacío y nadie podría proponer allí.
    @Published var countries: [Country] = []
    @Published var regionOptions: [String] = []
    @Published var styleOptions: [String] = []
    @Published var rockOptions: [String] = []
    private var schools: [School] = []

    private let submitSchool: SubmitSchoolUseCase
    private let getSchools: GetSchoolsUseCase
    init(
        submitSchool: SubmitSchoolUseCase = AppDependencies.shared.container.submitSchool,
        getSchools: GetSchoolsUseCase = AppDependencies.shared.container.getSchools
    ) {
        self.submitSchool = submitSchool
        self.getSchools = getSchools
    }

    /// Carga las opciones de los desplegables desde el catálogo (valores únicos).
    func loadOptions() async {
        guard let list = try? await getSchools.invoke(
            region: nil, style: nil, rockType: nil, lat: nil, lon: nil, radioKm: nil
        ) else { return }
        schools = list
        regionOptions = unique(list.map { $0.region })
        // Sin red se cae a España, que es lo que había antes del catálogo.
        countries = (try? await AppDependencies.shared.container.getCountries.invoke())
            ?? [Country(code: "ES", name: "España", regions: regionOptions)]
        // Las escuelas mixtas guardan "Vía,Bloque" en un solo campo — se
        // trocea para que el desplegable/chips ofrezcan valores sueltos.
        styleOptions = unique(list.flatMap { ($0.style ?? "").split(separator: ",").map(String.init) })
        rockOptions = unique(list.map { $0.rockType })
    }

    /// Regiones del país elegido, del catálogo del servidor.
    var regionsForCountry: [String] {
        let delCatalogo = countries.first { $0.code == country }?.regions ?? []
        // Si el catálogo no llegó (sin red), se sigue con lo que se sabe.
        return delCatalogo.isEmpty ? regionOptions : delCatalogo
    }

    /// Localidades del catálogo, filtradas por la región elegida (si la hay).
    /// Mismo criterio que Android: si no hay región, todas; si hay, solo las de
    /// esa región. Evita listar localidades que no pertenecen a la región.
    func locationOptions(forRegion region: String) -> [String] {
        let r = region.trimmingCharacters(in: .whitespaces)
        let scope = r.isEmpty ? schools
            : schools.filter { $0.region?.caseInsensitiveCompare(r) == .orderedSame }
        return unique(scope.map { $0.location })
    }

    private func unique(_ raw: [String?]) -> [String] {
        Array(Set(raw.compactMap { $0 }.filter { !$0.isEmpty })).sorted()
    }

    var canSubmit: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty
        && parseDouble(lat) != nil && parseDouble(lon) != nil
    }

    /// Pega texto de Google Maps ("40.42, -3.70") y rellena lat/lon.
    func applyPaste(_ text: String) {
        if let (la, lo) = SubmitSchoolViewModel.parseCoords(text) {
            set(la, lo)
        } else {
            coordsError = true
        }
    }

    func set(_ la: Double, _ lo: Double) {
        lat = String(format: "%.6f", la)
        lon = String(format: "%.6f", lo)
        coordsError = false
    }

    var point: CLLocationCoordinate2D? {
        guard let la = parseDouble(lat), let lo = parseDouble(lon) else { return nil }
        return CLLocationCoordinate2D(latitude: la, longitude: lo)
    }

    func submit() async {
        guard let la = parseDouble(lat), let lo = parseDouble(lon) else { return }
        saving = true; errorText = nil
        defer { saving = false }
        let req = SubmitSchoolRequest(
            name: name.trimmingCharacters(in: .whitespaces),
            region: region.nilIfBlank,
            style: selectedStyles.isEmpty ? nil : selectedStyles.sorted().joined(separator: ","),
            rockType: rockType.nilIfBlank,
            lat: la, lon: lo,
            location: location.nilIfBlank,
            source: nil,
            notes: notes.nilIfBlank,
            country: country
        )
        do {
            _ = try await submitSchool.invoke(req: req)
            done = true
        } catch {
            errorText = L("No se pudo enviar la propuesta. Revisa la conexión.")
        }
    }

    private func parseDouble(_ s: String) -> Double? {
        Double(s.replacingOccurrences(of: ",", with: "."))
    }

    /// Parser tolerante: extrae los 2 primeros números del texto (lat, lon) y
    /// valida rangos. Espejo de parseCoordinates() de Android.
    static func parseCoords(_ raw: String) -> (Double, Double)? {
        let matches = raw.matches(of: /-?\d+[.,]?\d*/).map { String($0.output) }
        guard matches.count >= 2 else { return nil }
        guard let la = Double(matches[0].replacingOccurrences(of: ",", with: ".")),
              let lo = Double(matches[1].replacingOccurrences(of: ",", with: ".")) else { return nil }
        if la < -90 || la > 90 || lo < -180 || lo > 180 { return nil }
        return (la, lo)
    }
}

struct SubmitSchoolView: View {
    @StateObject private var vm = SubmitSchoolViewModel()
    @Environment(\.dismiss) private var dismiss
    @State private var showMap = false

    var body: some View {
        NavigationStack {
            Group {
                if vm.done {
                    successView
                } else {
                    form
                }
            }
            .background(Cumbre.bg.ignoresSafeArea())
            .navigationTitle("Proponer escuela")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(NSLocalizedString("common_close", comment: "")) { dismiss() }.foregroundStyle(Cumbre.ink3)
                }
            }
            .task { await vm.loadOptions() }
        }
    }

    private var form: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                field(L("NOMBRE"), $vm.name, L("ej: La Pedriza"))
                // PAÍS antes que REGIÓN: las regiones dependen del país.
                if vm.countries.count > 1 {
                    pickerField(L("PAÍS"), Binding(
                        get: { vm.countries.first { $0.code == vm.country }?.name ?? "España" },
                        set: { nombre in
                            vm.country = vm.countries.first { $0.name == nombre }?.code ?? "ES"
                            vm.region = ""      // cada país tiene sus regiones
                            vm.location = ""
                        }), vm.countries.map { $0.name })
                }
                pickerField(L("REGIÓN"), $vm.region, vm.regionsForCountry)
                    .onChange(of: vm.region) { _, _ in vm.location = "" }   // resetea localidad al cambiar región
                styleChips
                pickerField(L("TIPO DE ROCA"), $vm.rockType, vm.rockOptions)

                coordinates

                pickerField(L("UBICACIÓN"), $vm.location, vm.locationOptions(forRegion: vm.region))
                field(L("NOTAS"), $vm.notes, L("Cualquier info útil"))

                if let e = vm.errorText {
                    Text(e).font(.system(size: 13)).foregroundStyle(Cumbre.bad)
                }

                Button {
                    Task { await vm.submit() }
                } label: {
                    HStack {
                        if vm.saving { ProgressView().tint(.white) }
                        Text(NSLocalizedString("propose_submit", comment: "")).font(Cumbre.mono(13, .bold)).tracking(0.8)
                    }
                    .foregroundStyle(.white).padding(.vertical, 14).frame(maxWidth: .infinity)
                    .background(vm.canSubmit ? Cumbre.terra : Cumbre.ink3.opacity(0.5), in: Capsule())
                }
                .buttonStyle(.plain)
                .disabled(!vm.canSubmit || vm.saving)
                .padding(.top, 4)
            }
            .padding(16)
        }
    }

    private var coordinates: some View {
        let done = vm.point != nil
        return VStack(alignment: .leading, spacing: 8) {
            Text(L("COORDENADAS")).eyebrow()
            HStack(spacing: 12) {
                Image(systemName: done ? "checkmark" : "mappin.and.ellipse")
                    .foregroundStyle(Cumbre.terra)
                    .frame(width: 44, height: 44).background(Cumbre.terra.opacity(0.14), in: Circle())
                VStack(alignment: .leading, spacing: 2) {
                    Text(done ? "\(vm.lat), \(vm.lon)" : L("Aún sin coordenadas"))
                        .font(.system(size: 16)).foregroundStyle(Cumbre.ink)
                    Text(vm.coordsError ? L("No reconozco eso. Copia las coordenadas en Google Maps")
                         : done ? L("Ubicación detectada")
                         : L("Pégalas, usa tu ubicación o búscalas en el mapa"))
                        .font(.system(size: 13)).foregroundStyle(vm.coordsError ? Cumbre.bad : Cumbre.ink3)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 0)
            }
            .padding(12).frame(maxWidth: .infinity)
            .background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 16))
            HStack(spacing: 8) {
                coordsAction("doc.on.clipboard", L("Pegar")) { vm.applyPaste(UIPasteboard.general.string ?? "") }
                coordsAction("location.fill", L("Estoy aquí")) {
                    Task {
                        if let here = await OneShotPosition.current() { vm.set(here.latitude, here.longitude) }
                        else { vm.coordsError = true }
                    }
                }
                coordsAction("map", L("En el mapa")) { showMap = true }
            }
        }
        .fullScreenCover(isPresented: $showMap) {
            MapPointPicker(start: vm.point) { vm.set($0.latitude, $0.longitude) }
        }
    }

    private func coordsAction(_ icon: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 18))
                Text(label).font(.system(size: 14, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7)
            }
            .foregroundStyle(Cumbre.terra)
            .frame(maxWidth: .infinity).padding(.vertical, 12)
            .background(Cumbre.terra.opacity(0.14), in: RoundedRectangle(cornerRadius: 16))
        }.buttonStyle(.plain)
    }

    private var successView: some View {
        VStack(spacing: 16) {
            Image(systemName: "checkmark.seal.fill").font(.system(size: 56)).foregroundStyle(Cumbre.ok)
            Text("¡Propuesta enviada!").font(Cumbre.serif(24, .bold)).foregroundStyle(Cumbre.ink)
            Text("La revisaremos en 24-48 h. Gracias por aportar a la comunidad.")
                .font(.system(size: 15)).foregroundStyle(Cumbre.ink2)
                .multilineTextAlignment(.center).padding(.horizontal, 24)
            Button(NSLocalizedString("common_close", comment: "")) { dismiss() }
                .font(Cumbre.mono(12, .bold)).tracking(0.8).foregroundStyle(Cumbre.ink)
                .padding(.vertical, 14).padding(.horizontal, 32)
                .padding(.top, 8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity).padding(32)
    }

    /// Estilo: chips multi-selección — una escuela puede ser vía Y bloque a
    /// la vez (ej. La Pedriza), a diferencia de los demás desplegables.
    private var styleChips: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("ESTILO").eyebrow()
            HStack(spacing: 8) {
                ForEach(vm.styleOptions.isEmpty ? ["Vía", "Bloque"] : vm.styleOptions, id: \.self) { opt in
                    let selected = vm.selectedStyles.contains(opt)
                    Button {
                        if selected { vm.selectedStyles.remove(opt) } else { vm.selectedStyles.insert(opt) }
                    } label: {
                        Text(opt).font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(selected ? .white : Cumbre.terra)
                            .padding(.horizontal, 22).padding(.vertical, 11)
                            .background(selected ? Cumbre.terra : Cumbre.terra.opacity(0.14), in: Capsule())
                    }.buttonStyle(.plain)
                }
                Spacer()
            }
        }
    }

    private func field(_ label: String, _ text: Binding<String>, _ ph: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).eyebrow()
            TextField(ph, text: text).font(.system(size: 15)).foregroundStyle(Cumbre.ink)
                .padding(14).background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 16))
        }
    }

    /// Campo desplegable con valores del catálogo (evita erratas). La última
    /// opción "Otro…" muestra un campo de texto para casos no listados.
    @ViewBuilder
    private func pickerField(_ label: String, _ value: Binding<String>, _ options: [String]) -> some View {
        let isOther = !value.wrappedValue.isEmpty && !options.contains(value.wrappedValue)
        VStack(alignment: .leading, spacing: 6) {
            Text(label).eyebrow()
            Menu {
                ForEach(options, id: \.self) { opt in
                    Button(opt) { value.wrappedValue = opt }
                }
                Divider()
                Button("Otro…") { value.wrappedValue = " " }   // espacio → modo "otro"
            } label: {
                HStack {
                    Text(value.wrappedValue.trimmingCharacters(in: .whitespaces).isEmpty ? L("Seleccionar…") : value.wrappedValue)
                        .foregroundStyle(value.wrappedValue.trimmingCharacters(in: .whitespaces).isEmpty ? Cumbre.ink3 : Cumbre.ink)
                    Spacer()
                    Image(systemName: "chevron.down").font(.system(size: 12)).foregroundStyle(Cumbre.ink3)
                }
                .font(.system(size: 15))
                .padding(14).background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 16))
            }
            if isOther {
                TextField("Escribe el valor", text: value)
                    .font(.system(size: 15)).foregroundStyle(Cumbre.ink)
                    .padding(14).background(Cumbre.cardBg, in: RoundedRectangle(cornerRadius: 16))
            }
        }
    }
}

private extension String {
    var nilIfBlank: String? { trimmingCharacters(in: .whitespaces).isEmpty ? nil : self }
}
