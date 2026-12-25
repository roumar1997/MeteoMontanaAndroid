import CoreLocation
import Shared
import SwiftUI

/// Lo que se ve de una propuesta: las fotos comparadas, lo que cambia, el mapa, cómo queda la piedra y quién la manda.
struct AdminProposalBody: View {
    let proposal: AdminProposal
    @StateObject private var blocks: AdminLoader<[Block]>
    @StateObject private var author: AdminLoader<ContributorItem?>
    @State private var map = false

    init(proposal: AdminProposal) {
        self.proposal = proposal
        let school = proposal.change?.schoolId, uid = proposal.authorUid
        _blocks = StateObject(wrappedValue: AdminLoader {
            guard let school else { return [] }
            return try await AppDependencies.shared.container.getBlocks.invoke(schoolId: school)
        })
        _author = StateObject(wrappedValue: AdminLoader {
            guard let uid else { return nil }
            return try await AppDependencies.shared.container.getContributors.invoke(uid: uid).first
        })
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            // Sin las piedras de la escuela no se sabe qué cambia: mejor decirlo que enseñarlo a medias.
            AdminLoaded(blocks, rows: 4) { list in
                let target = list.first { $0.id == proposal.change?.targetBlockId }
                if let c = proposal.change, c.type.uppercased() == "BOULDER" { photos(c, target) } else if let p = proposal.change?.photoUrl?.nilIfBlank { AdminZoomPhoto(photo: p) }
                facts(AdminDiff(proposal, blocks: list), target)
                place(list)
                if let c = proposal.change, c.type.uppercased() == "BOULDER" { result(c, target) }
            }
            .task { await blocks.loadIfNeeded() }
            AdminAuthorCard(proposal: proposal, loader: author).task { await author.loadIfNeeded() }
            if let t = proposal.target, !proposal.pending { AdminModifyButton(target: t) }
        }
    }

    /// Una vez aprobada, la piedra ya está como se propuso: no hay con qué comparar.
    @ViewBuilder private func photos(_ c: Contribution, _ target: Block?) -> some View {
        let approved = !proposal.pending && !proposal.rejected
        let faces = AdminFace.all(vias: TopoParse.proposedVias(c.bloquesJson), cover: c.photoUrl, target: target)
        ForEach(faces.indices, id: \.self) { i in AdminFaceView(face: faces[i], compare: !approved) }
        if faces.allSatisfy({ $0.newPhoto == nil }) { AdminEmpty("Sin foto: no la adjuntó quien la manda") }
    }

    private func facts(_ diff: AdminDiff, _ target: Block?) -> some View {
        PageCard {
            VStack(alignment: .leading, spacing: 2) {
                Text(title(target)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink)
                if let c = proposal.change {
                    NavigationLink { SchoolDetailLoaderView(schoolId: c.schoolId) } label: {
                        HStack(spacing: 4) { Text(c.schoolName); Image(systemName: "chevron.right").font(.system(size: 10, weight: .bold)) }
                            .font(.system(size: 13.5, weight: .semibold)).foregroundStyle(Cumbre.terra).frame(minHeight: 34).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
                if !proposal.summary.isEmpty { Text(proposal.summary).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2) }
            }
            ForEach(diff.changes.indices, id: \.self) { i in
                RowRule()
                AdminChangeRow(change: diff.changes[i])
            }
            if proposal.change?.type.uppercased() == "SCHOOL_STYLE_CORRECTION" {
                AdminQuote(text: "El servidor no manda qué estilo propone. Míralo en la ficha al aprobarla.")
            }
            if !diff.same.isEmpty {
                Label("No cambia: " + sameText(diff.same), systemImage: "lock")
                    .font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
            }
            if let note = proposal.note { AdminQuote(label: "Lo que cuenta", text: note) }
            if let why = proposal.reason { AdminQuote(label: "Motivo", text: why) }
        }
        .fixedSize(horizontal: false, vertical: true).guideTarget("proposal.changes")
    }

    /// «el nombre, el grado y el inicio».
    private func sameText(_ parts: [String]) -> String {
        guard parts.count > 1, let last = parts.last else { return parts.first ?? "" }
        return parts.dropLast().joined(separator: ", ") + (last.hasPrefix("i") ? " e " : " y ") + last
    }

    private func title(_ target: Block?) -> String {
        guard let c = proposal.change, let target, c.type.uppercased() != "BLOCK_NAME_CORRECTION" else { return proposal.name }
        return target.placeName
    }

    /// Dónde cae, con lo que ya hay alrededor. Corregir un nombre o el dibujo no lo mueve de sitio.
    @ViewBuilder private func place(_ list: [Block]) -> some View {
        if let c = proposal.change {
            let moves = ["PARKING", "SECTOR", "POSITION_CORRECTION", "ASSIGN_SECTOR"].contains(c.type.uppercased())
            if moves || (c.type.uppercased() == "BOULDER" && (c.targetBlockId == nil || c.path?.nilIfBlank != nil)) {
                Button { map = true } label: {
                    ContributionMiniMap(contribution: c, blocks: list).aspectRatio(moves ? 1.1 : 1.6, contentMode: .fit)
                        .overlay(alignment: .bottomTrailing) { AdminZoomIcon() }
                        .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous)).contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityLabel("Ver en el mapa")
                .sheet(isPresented: $map) { ContributionMapSheet(contribution: c) }
            }
        } else {
            AdminSchoolMap(at: proposal.place, name: proposal.name)
                .aspectRatio(1.1, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
        }
    }

    @ViewBuilder private func result(_ c: Contribution, _ target: Block?) -> some View {
        let lines = AdminResultLine.all(c, target: target)
        if !lines.isEmpty {
            AdminHeading(target == nil ? "Sus bloques" : "Así queda la piedra")
            VStack(spacing: 0) {
                ForEach(Array(lines.enumerated()), id: \.element.id) { i, l in
                    if i > 0 { RowRule() }
                    AdminResultRow(number: i + 1, line: l)
                }
            }
            .padding(.horizontal, 14).padding(.vertical, 4).floatingCard()
        }
    }
}

/// La escuela propuesta con el mismo punto que tendrá en Escuelas, sobre el satélite.
private struct AdminSchoolMap: View {
    let at: CLLocationCoordinate2D
    let name: String
    @StateObject private var map = PinMapState()

    var body: some View {
        PinMap(pins: [MapPin(id: "new", lat: at.latitude, lon: at.longitude, image: PinKey.school(nil, wet: false, selected: true),
                             labelled: PinKey.school(nil, wet: false, selected: true, label: name))],
               paint: PinImages.paint, state: map, frame: WeatherFrames.shared.aroundMe(lat: at.latitude, lon: at.longitude),
               frameKey: "\(at.latitude),\(at.longitude)", onSelect: { _ in })
    }
}

private struct AdminResultRow: View {
    let number: Int
    let line: AdminResultLine
    var body: some View {
        let style = GradeColor.chipStyle(line.line.grade)
        HStack(spacing: 10) {
            Text("\(number)").font(.system(size: 12.5, weight: .bold)).foregroundStyle(style.dark ? Color(hex: 0x1C1B18) : .white).frame(width: 26, height: 26).background(style.stroke, in: Circle())
            TwoLines(line.line.name?.nilIfBlank ?? "Sin nombre", adminJoin(line.line.variant, startTypeLabel(line.line.startType)))
            if line.mark == .new { AdminTag("Nuevo", .ok) }
            if line.mark == .changed { AdminTag("Cambia", .warn) }
            GradePill(grade: line.line.grade, small: true)
        }
        .padding(.vertical, 8).frame(minHeight: 50)
    }
}

/// Un dato: cómo estaba, tachado, y cómo queda.
struct AdminChangeRow: View {
    let change: AdminChange
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(change.label).font(.system(size: 12, weight: .semibold)).foregroundStyle(Cumbre.ink2)
            if let old = change.old {
                FlowLayoutView(spacing: 6) {
                    Text(old).strikethrough().foregroundStyle(Cumbre.ink2)
                    Image(systemName: "arrow.right").font(.system(size: 11, weight: .semibold)).foregroundStyle(Cumbre.ink3).padding(.top, 3)
                    if change.new.count < 30 { Text(change.new).fontWeight(.bold).foregroundStyle(Cumbre.ink) }
                }
                if change.new.count >= 30 { Text(change.new).fontWeight(.bold).foregroundStyle(Cumbre.ink) }
            } else {
                Label(change.new, systemImage: "plus").foregroundStyle(Cumbre.ok).fontWeight(.semibold)
            }
        }
        .font(.system(size: 14)).fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity, alignment: .leading).accessibilityElement(children: .combine)
    }
}

/// Una foto con sus líneas: como estaba, como queda o las dos a la vez.
private struct AdminFaceView: View {
    enum Mode { case before, both, after }
    let face: AdminFace
    let compare: Bool
    @State private var mode: Mode = .both

    var body: some View {
        let comparing = compare && face.comparable
        let shown: Mode = comparing ? mode : .after
        VStack(alignment: .leading, spacing: 8) {
            if comparing {
                FloatingSegmented(segments: [FloatingSegment(Mode.before, "Antes"), FloatingSegment(.both, "Las dos"), FloatingSegment(.after, "Ahora")], selected: mode) { mode = $0 }
                    .guideTarget("proposal.compare")
            }
            switch shown {
            case .before: before
            case .after: after
            case .both:
                // Con otra foto las líneas no se pueden superponer: una debajo de otra.
                if face.photoChanged {
                    caption("Como estaba", dashed: true)
                    before
                    caption("Como queda", dashed: false)
                    after
                } else {
                    AdminZoomPhoto(photo: face.newPhoto, lines: face.lines, kept: face.kept, old: face.replaced)
                    FlowLayoutView(spacing: 14) { if !face.replaced.isEmpty { caption("Como estaba", dashed: true) }; caption("Como queda", dashed: false) }
                }
            }
            if compare && !comparing && face.oldPhoto != nil { AdminLead("El dibujo y la foto no cambian.") }
        }
    }

    private var before: some View { AdminZoomPhoto(photo: face.oldPhoto, lines: face.oldLines) }
    private var after: some View { AdminZoomPhoto(photo: face.newPhoto, lines: face.lines, kept: face.kept) }

    private func caption(_ text: String, dashed: Bool) -> some View {
        HStack(spacing: 6) {
            Path { p in
                p.move(to: CGPoint(x: 0, y: 2))
                p.addLine(to: CGPoint(x: 22, y: 2))
            }
            .stroke(dashed ? Cumbre.ink3 : Cumbre.terra, style: StrokeStyle(lineWidth: 3, dash: dashed ? [5, 4] : []))
            .frame(width: 22, height: 4)
            Text(text).font(.system(size: 12.5, weight: .semibold)).foregroundStyle(Cumbre.ink2).fixedSize()
        }
        .padding(.leading, 4)
    }
}

struct AdminZoomIcon: View {
    var body: some View {
        Image(systemName: "arrow.up.left.and.arrow.down.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
            .frame(width: 36, height: 36).background(Cumbre.bg.opacity(0.93), in: Circle()).padding(10)
    }
}

/// Foto con sus líneas; tocarla la abre a pantalla completa, donde se amplía con dos dedos.
struct AdminZoomPhoto: View {
    let photo: String?
    var lines: [TopoLineVM] = []
    var kept: [TopoLineVM] = []
    var old: [TopoLineVM] = []
    @State private var open = false

    var body: some View {
        if let photo = photo?.nilIfBlank {
            Button { open = true } label: {
                TopoPhotoView(photoUrl: photo, lines: lines, normalLines: kept, referenceLines: old)
                    .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
                    .overlay(alignment: .bottomTrailing) { AdminZoomIcon() }.contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityLabel("Ampliar la foto")
            .fullScreenCover(isPresented: $open) {
                ZStack(alignment: .topTrailing) {
                    Color.black.ignoresSafeArea()
                    TopoPhotoView(photoUrl: photo, lines: lines, normalLines: kept, referenceLines: old, interactive: true)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    Button { open = false } label: {
                        Image(systemName: "xmark").font(.system(size: 16, weight: .semibold)).foregroundStyle(.white).frame(width: 44, height: 44)
                            .background(.black.opacity(0.5), in: Circle())
                    }
                    .buttonStyle(.plain).padding(12).accessibilityLabel(L("common_close"))
                }
            }
        }
    }
}

/// Quién la manda y cuánto ha aportado: tocarlo abre su ficha.
private struct AdminAuthorCard: View {
    let proposal: AdminProposal
    @ObservedObject var loader: AdminLoader<ContributorItem?>

    var body: some View {
        if let uid = proposal.authorUid?.nilIfBlank {
            AdminRows { AdminPersonRow(uid: uid, name: proposal.authorName ?? "Alguien", photo: proposal.authorPhoto, detail: detail) }
        }
    }

    private var detail: String {
        guard let found = loader.value else { return "" }
        guard let c = found else { return "Su primera propuesta" }
        return adminJoin(adminCount(Int(c.approved), "aprobada", "aprobadas"), adminCount(Int(c.rejected), "rechazada", "rechazadas"))
    }
}

/// Cambiar lo que salió de una propuesta ya revisada: la escuela o la piedra.
private struct AdminModifyButton: View {
    let target: AdminProposal.Target
    @State private var school: School?
    @State private var block: Block?
    @State private var busy = false

    var body: some View {
        WideButton(busy ? "Abriendo…" : "Modificar", look: .soft, enabled: !busy, icon: "pencil") { Task { await open() } }
            .sheet(item: $school) { EditSchoolSheet(school: $0) }
            .sheet(item: $block) { BlockManageSheet(block: $0, onMove: { _ in }, onDone: {}, showMoveOnMap: false) }
    }

    private func open() async {
        busy = true
        defer { busy = false }
        let c = AppDependencies.shared.container
        switch target {
        case .school(let id): school = await adminTry { try await c.getSchoolById.invoke(id: id) }
        case .block(let id): block = await adminTry { try await c.getBlock.invoke(blockId: id) }
        }
    }
}
