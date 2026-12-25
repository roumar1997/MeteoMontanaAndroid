import CoreLocation
import Shared
import SwiftUI

/// Todas las escuelas, para entrar a cambiar lo que haga falta.
struct AdminSchoolsView: View {
    @ObservedObject private var schools = AdminSchools.shared
    @State private var query = ""
    /// Las que tienen un cierre o un aviso en vigor hoy.
    @State private var warned: Set<String> = []

    var body: some View {
        AdminScreen(title: "Escuelas", refresh: { await load(force: true) }) {
            AdminSearch(hint: "Buscar escuela", text: $query)
            AdminLoaded(schools.loader, rows: 9) { all in
                let shown = matches(all)
                if shown.isEmpty { AdminEmpty("Ninguna se llama así") } else {
                    AdminList(shown, id: \.id) { s in
                        NavigationLink { AdminSchoolPage(school: s) } label: { row(s) }.buttonStyle(.plain)
                    }
                }
            }
        }
        .task { await load(force: false) }
    }

    private func load(force: Bool) async {
        await schools.load(force: force)
        if let active = try? await AppDependencies.shared.container.getActiveRestrictions.invoke(forceRefresh: force) { warned = Set(active.map(\.schoolId)) }
    }

    private func matches(_ all: [School]) -> [School] {
        let q = query.trimmingCharacters(in: .whitespaces)
        guard !q.isEmpty else { return all }
        return all.filter { s in [s.name, s.location ?? "", s.region ?? ""].contains { $0.localizedStandardContains(q) } }
    }

    private func row(_ s: School) -> some View {
        AdminLine(title: s.name, detail: adminJoin(s.location, s.region)) {
            Image(systemName: "mountain.2").font(.system(size: 16)).foregroundStyle(Cumbre.terra).frame(width: 40, height: 40)
                .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        } trail: {
            if warned.contains(s.id) { AdminTag("Aviso", .bad) }
            AdminChevron()
        }
    }
}

/// Una escuela: dónde está, qué restricciones tiene y todo lo que se le puede cambiar.
struct AdminSchoolPage: View {
    @State private var school: School
    @StateObject private var blocks: AdminLoader<[Block]>
    @StateObject private var restrictions: AdminLoader<[Restriction]>
    @State private var editing = false

    init(school: School) {
        _school = State(initialValue: school)
        let id = school.id
        _blocks = StateObject(wrappedValue: AdminLoader { try await AppDependencies.shared.container.getBlocks.invoke(schoolId: id) })
        _restrictions = StateObject(wrappedValue: AdminLoader { try await AppDependencies.shared.container.getSchoolRestrictions.invoke(schoolId: id) })
    }

    var body: some View {
        AdminScreen(title: school.name, refresh: { await load() }) {
            AerialPhoto(lat: school.lat, lon: school.lon, zoom: 14)
                .overlay { Image("ic_map_school").resizable().scaledToFit().frame(width: 34, height: 34) }
                .aspectRatio(2.6, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous)).accessibilityHidden(true)
            AdminLead(adminJoin(school.location, school.region, counts))
            ForEach(restrictions.value ?? [], id: \.id) { r in
                HStack(alignment: .top, spacing: 10) {
                    RestrictionMark(kind: r.kind, size: 20)
                    TwoLines(adminJoin(restrictionWhenText(r), restrictionPlace(r, blocks: blocks.value ?? [])), r.reason)
                }
                .padding(14).background(restrictionColor(r.kind).opacity(0.12), in: RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
            }
            AdminRows {
                NavigationLink { SchoolDetailView(school: school) } label: { AdminMenuLabel(icon: "eye", label: "Ver la ficha") }.buttonStyle(.plain)
                RowRule()
                NavigationLink { AdminRestrictionsView(school: school, blocks: blocks, loader: restrictions) } label: {
                    AdminMenuLabel(icon: "exclamationmark.circle", label: "Restricciones", value: restrictions.value.map { $0.isEmpty ? "ninguna" : "\($0.count)" } ?? "")
                }
                .buttonStyle(.plain)
                RowRule()
                NavigationLink { AdminStonesView(school: school, loader: blocks) } label: { AdminMenuLabel(icon: "mountain.2", label: "Piedras", value: "mover, editar, borrar") }.buttonStyle(.plain)
                RowRule()
                NavigationLink { AdminReorderView(school: school, loader: blocks) } label: { AdminMenuLabel(icon: "arrow.up.arrow.down", label: "Ordenar piedras") }.buttonStyle(.plain)
                RowRule()
                Button { editing = true } label: { AdminMenuLabel(icon: "pencil", label: "Editar datos") }.buttonStyle(.plain)
            }
        }
        .task { await load() }
        .sheet(isPresented: $editing) { EditSchoolSheet(school: school) { Task { await reread() } } }
    }

    private var counts: String? {
        guard let all = blocks.value else { return nil }
        return adminJoin(adminCount(all.filter { $0.type.uppercased() == "BLOCK" }.count, "piedra", "piedras"),
                         adminCount(all.filter { $0.type.uppercased() == "ZONE" }.count, "sector", "sectores"))
    }

    private func load() async {
        async let a: Void = blocks.load()
        async let b: Void = restrictions.load()
        _ = await (a, b)
    }

    /// Con los datos nuevos, también en la lista de la que se viene.
    private func reread() async {
        let id = school.id
        if let fresh = await adminTry({ try await AppDependencies.shared.container.getSchoolById.invoke(id: id) }) { school = fresh }
        await AdminSchools.shared.load(force: true)
    }
}

/// Nombre, sitio, zona, estilo y roca de una escuela que ya está.
struct EditSchoolSheet: View {
    let school: School
    var onDone: () -> Void = {}
    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var location: String
    @State private var region: String
    @State private var style: String
    @State private var rockType: String
    @State private var busy = false

    init(school: School, onDone: @escaping () -> Void = {}) {
        self.school = school
        self.onDone = onDone
        _name = State(initialValue: school.name)
        _location = State(initialValue: school.location ?? "")
        _region = State(initialValue: school.region ?? "")
        _style = State(initialValue: school.style ?? "")
        _rockType = State(initialValue: school.rockType ?? "")
    }

    var body: some View {
        FloatingSheet(title: "Editar datos", subtitle: school.name) {
            VStack(alignment: .leading, spacing: 14) {
                AdminLabeledField(label: "Nombre", text: $name)
                AdminLabeledField(label: "Zona", hint: "Comunidad o provincia", text: $region)
                AdminLabeledField(label: "Dónde está", hint: "Pueblo o sierra", text: $location)
                AdminLabeledField(label: "Roca", hint: "Caliza, granito…", text: $rockType)
                AdminLabeledField(label: "Estilo", hint: "Boulder, Deportiva…", text: $style)
            }
            .padding(.top, 6)
        } footer: {
            WideButton(busy ? "Guardando…" : "Guardar", enabled: !busy && name.nilIfBlank != nil) { Task { await save() } }
        }
    }

    private func save() async {
        busy = true
        let done = await adminDo {
            _ = try await AppDependencies.shared.container.editSchool.invoke(
                schoolId: school.id, name: name.trimmingCharacters(in: .whitespaces), location: location.trimmingCharacters(in: .whitespaces),
                region: region.trimmingCharacters(in: .whitespaces), style: style.trimmingCharacters(in: .whitespaces),
                rockType: rockType.trimmingCharacters(in: .whitespaces))
        }
        busy = false
        if done { dismiss(); onDone() }
    }
}
