import Shared
import SwiftUI

/// Lo que la ficha de la piedra pide a quien la abre. Lo que falta no se ofrece (una escuela guardada no se edita).
struct StoneHost {
    /// Editar, por la línea elegida si la hay.
    var onEdit: ((String?) -> Void)?
    var onSector: (() -> Void)?
    var onDelete: (() -> Void)?
    var onShowOnMap: (() -> Void)?
    /// Han cambiado las estrellas de una línea.
    var onRated: () -> Void = {}
}

/// Lo que se abre encima de la ficha de la piedra.
enum StoneSheet: Identifiable {
    case vote(BlockLine), comments(BlockLine), videos(VideosOf), addVideo(VideosOf), aspect(Int?), delete
    var id: String {
        switch self {
        case .vote(let l): return "vote-\(l.id)"
        case .comments(let l): return "comments-\(l.id)"
        case .videos(let v): return "videos-\(v.line?.id ?? "")"
        case .addVideo(let v): return "add-\(v.line?.id ?? "")"
        case .aspect(let i): return "aspect-\(i ?? -1)"
        case .delete: return "delete"
        }
    }
}

/// Ficha de una piedra: fotos con sus líneas, dónde está y todo lo que se puede hacer con cada línea. Gemela de `StonePage.kt`.
struct StonePage: View {
    let block: Block
    var school: String?
    var rock: String?
    var sector: String?
    /// Línea por la que se entra: su id o, en enlaces antiguos, su nombre.
    var openLine: String?
    /// Con filtro de grado, las líneas que lo cumplen: el resto se ve apagado.
    var matching: Set<String>?
    var host = StoneHost()

    @Environment(\.dismiss) private var dismiss
    @Environment(\.schoolRestrictions) private var restrictions
    @StateObject private var ascents = AscentFlow()
    @StateObject private var journal = StoneJournal()
    @StateObject private var votes = CommunityVoteStore()
    @StateObject private var links = BetaLinksStore()
    @StateObject private var comments = LineCommentsStore()
    @ObservedObject private var moderation = ModerationStore.shared
    @State private var selected: String?
    @State private var page = 0
    @State private var sheet: StoneSheet?
    @State private var sharing: StoneToShare?
    @State private var ratings: [String: LineStars] = [:]

    var body: some View {
        let faces = block.stoneFaces
        ScrollViewReader { proxy in
            ScrollView {
                VStack(spacing: 8) {
                    RestrictionBanner(items: restrictions?.forBlockId(block.id) ?? []).clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous))
                    StonePhotos(faces: faces, page: $page, selected: selected).guideTarget("detail_stone.photo").id("photo")
                    StonePlaceRow(block: block, school: school, sector: sector, rock: rock, onSchool: { dismiss() }, onShowOnMap: host.onShowOnMap)
                    StoneAspectCard(photo: viewed(faces), votes: votes) { sheet = .aspect(viewed(faces)) }
                        .task(id: viewed(faces)) { if let photo = viewed(faces) { await votes.loadSun(blockId: block.id, photoIndex: photo) } }
                    if !block.lines.isEmpty { lines(faces, proxy) }
                    StoneAbout(block: block, videos: links(of: nil).count) {
                        sheet = .videos(VideosOf(line: nil, title: stoneName(block.name), photo: faces.withPhoto.first?.photo))
                    }
                }
                .padding(.horizontal, Floating.side).padding(.top, 6).padding(.bottom, Floating.bubbleRoom)
            }
        }
        .safeAreaInset(edge: .top, spacing: 0) { header }
        .background(Cumbre.bg.ignoresSafeArea())
        .guideHost("detail_stone")
        .assistantRoom()
        .sheet(item: $sheet) { content($0) }
        .sheet(item: $sharing) { s in StoneSharePage(s) { sharing = nil }.risen() }
        .modifier(AscentHost(flow: ascents))
        .onAppear(perform: enter)
        .task { await load() }
    }

    /// La foto que se está viendo; con una sola, manda la piedra entera.
    private func viewed(_ faces: [StoneFace]) -> Int? { faces.withPhoto.count > 1 ? page : nil }

    private func enter() {
        ascents.onChanged = { Task { await journal.load(block, server: nil) } }
        guard selected == nil, let line = block.lineId(matching: openLine) else { return }
        selected = line
        page = block.stoneFaces.page(of: line) ?? 0
    }

    private func load() async {
        await journal.load(block, server: nil)
        async let mine: Void = loadDiary()
        async let video: Void = links.load(blockId: block.id)
        async let talk: Void = comments.load(blockId: block.id)
        async let aspects: Void = votes.loadOrientation(blockId: block.id)
        async let sun: Void = votes.loadSun(blockId: block.id, photoIndex: nil)
        async let grades: Void = votes.loadGradeCounts(lineIds: block.lines.map(\.id).filter { !$0.isEmpty })
        async let height: Void = votes.loadMyHeight()
        _ = await (mine, video, talk, aspects, sun, grades, height)
    }

    private func loadDiary() async {
        if await ascents.loadJournal() { await journal.load(block, server: ascents.journal) }
    }

    // MARK: - Cabecera

    private var header: some View {
        FloatingHeader {
            FloatingHeaderIcon(icon: "chevron.left", label: L("fl_back"), tint: Cumbre.ink) { dismiss() }.frame(width: 40)
            Text(stoneName(block.name)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            if let first = block.lines.first { FloatingHeaderIcon(icon: "square.and.arrow.up", label: L("fl_share_stone")) { share(first) }.frame(width: 40) }
            GuideHelpButton(topicKey: "detail_stone").font(.system(size: 19)).foregroundStyle(Cumbre.ink2).frame(width: 40, height: 44)
            if host.onEdit != nil || host.onSector != nil || host.onDelete != nil { menu }
        }
        .padding(.horizontal, Floating.side).padding(.top, 6).padding(.bottom, 2)
        .background(alignment: .top) { Cumbre.bg.frame(height: 30).ignoresSafeArea(edges: .top) }
    }

    private var menu: some View {
        Menu {
            if let edit = host.onEdit {
                Button { edit(selected) } label: { Label(L(block.lines.isEmpty ? "fl_add_lines" : "fl_edit_lines"), systemImage: "pencil") }
            }
            if let pick = host.onSector {
                Button { pick() } label: { Label(L(block.sectorBlockId == nil ? "fl_put_sector" : "fl_change_sector"), systemImage: "square.dashed") }
            }
            if host.onDelete != nil {
                Button(role: .destructive) { sheet = .delete } label: { Label(L("common_delete"), systemImage: "trash") }
            }
        } label: {
            Image(systemName: "ellipsis").font(.system(size: 19)).foregroundStyle(Cumbre.ink2).frame(width: 40, height: 44).contentShape(Rectangle())
        }
        .accessibilityLabel(L("fl_menu"))
    }

    // MARK: - Líneas

    /// Todas en una tarjeta, agrupadas por foto si hay varias.
    private func lines(_ faces: [StoneFace], _ proxy: ScrollViewProxy) -> some View {
        VStack(spacing: 0) {
            ForEach(faces) { face in
                if faces.count > 1 {
                    if face.id != faces.first?.id { Rectangle().fill(Cumbre.bg).frame(height: 6) }
                    let number = faces.withPhoto.firstIndex { $0.id == face.id }
                    FaceHeader(face: face, number: (number ?? 0) + 1, count: lineCount(face.lines.count, block.discipline)) { go(to: number, proxy) }
                }
                ForEach(face.lines) { item in
                    if item.indexInFace > 0 { Rectangle().fill(Cumbre.rule).frame(height: 1).padding(.horizontal, 14) }
                    row(item, face, faces, proxy)
                }
            }
        }
        .floatingCard()
    }

    private func row(_ item: StoneLine, _ face: StoneFace, _ faces: [StoneFace], _ proxy: ScrollViewProxy) -> some View {
        let line = item.line
        let of = VideosOf(line: line, title: item.title, photo: face.photo)
        let marks = marks(line)
        return StoneLineRow(
            title: item.title, item: item, marks: marks, selected: line.id == selected, dimmed: matching.map { !$0.contains(line.id) } ?? false, guided: item.number == 1,
            actions: LineActions(
                onSelect: { selected = line.id; go(to: faces.page(of: line.id), proxy) },
                onVote: { Task { await votes.loadGrade(lineId: line.id) }; sheet = .vote(line) },
                onTick: { tick(item, face, marks) },
                onRate: { rate(line, marks.stars, $0) },
                onVideos: { sheet = marks.videos > 0 ? .videos(of) : .addVideo(of) },
                onComments: { sheet = .comments(line) },
                onProject: { ascents.toggleProject(ref(item), isProject: marks.project) },
                onShare: { share(line) }
            ))
    }

    /// Lleva a la foto, si la tiene, y sube hasta ella.
    private func go(to photo: Int?, _ proxy: ScrollViewProxy) {
        withAnimation(.easeInOut(duration: 0.3)) {
            if let photo { page = photo }
            proxy.scrollTo("photo", anchor: .top)
        }
    }

    private func marks(_ line: BlockLine) -> LineMarks {
        let done = journal.done.contains(line.id)
        return LineMarks(
            done: done, ascent: done ? ascents.entry(line.id, in: block) : nil, project: journal.projects.contains(line.id),
            stars: ratings[line.id] ?? LineStars(average: line.avgStars?.doubleValue, mine: line.myStars?.intValue ?? 0),
            videos: links(of: line.id).count, comments: comments(of: line.id).count, badge: votes.gradeBadges[line.id])
    }

    /// La línea tal como la necesita el diario («Vía N» si no tiene nombre).
    private func ref(_ item: StoneLine) -> JournalLineRef {
        JournalLineRef(schoolId: block.schoolId, schoolName: school, sectorName: sector, discipline: block.discipline, blockId: block.id, lineId: item.line.id,
                       viaName: item.title, grade: item.line.grade)
    }

    private func tick(_ item: StoneLine, _ face: StoneFace, _ marks: LineMarks) {
        ascents.tap(PendingAscent(ref: ref(item), lineName: item.line.name.isEmpty ? nil : item.line.name, stoneName: stoneName(block.name), photo: face.photo,
                                  linePath: item.line.linePath, wasProject: marks.project, entry: marks.ascent), done: marks.done)
    }

    /// La estrella se ve al momento; si no llega al servidor, vuelve a como estaba.
    private func rate(_ line: BlockLine, _ before: LineStars, _ stars: Int) {
        ratings[line.id] = LineStars(average: before.average ?? Double(stars), mine: stars)
        Task {
            let useCase = AppDependencies.shared.container.rateLine
            let result: RatingResult? = await reporting(L("error_unknown")) {
                if stars == 0 { return try await useCase.unrate(blockId: block.id, lineId: line.id) }
                return try await useCase.rate(blockId: block.id, lineId: line.id, stars: Int32(stars))
            }
            ratings[line.id] = result.map { LineStars(average: Double($0.avgStars), mine: Int($0.myStars)) } ?? before
            if result != nil { host.onRated() }
        }
    }

    private func share(_ line: BlockLine) {
        sharing = StoneToShare(block: block, line: line, school: school ?? "", sector: sector, sender: .me(lines: journal.done))
    }

    // MARK: - Lo que pone la gente

    /// Los más nuevos primero. Lo denunciado desaparece para quien lo denuncia.
    private func links(of lineId: String?) -> [BetaLink] {
        links.links.filter { $0.blockId == block.id && $0.lineId == lineId && !moderation.hiddenIds.contains("BETA_LINK:\($0.id)") }
            .sorted { ($0.createdAt ?? "") > ($1.createdAt ?? "") }
    }

    /// Los más útiles primero; a igualdad, los más nuevos.
    private func comments(of lineId: String?) -> [LineComment] {
        comments.comments.filter { $0.blockId == block.id && $0.lineId == lineId && !moderation.hiddenIds.contains("COMMENT:\($0.id)") }
            .sorted {
                let a = $0.upvotesCount - $0.downvotesCount, b = $1.upvotesCount - $1.downvotesCount
                return a != b ? a > b : ($0.createdAt ?? "") > ($1.createdAt ?? "")
            }
    }

    private func swap(_ next: StoneSheet) {
        sheet = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { sheet = next }
    }

    @ViewBuilder private func content(_ which: StoneSheet) -> some View {
        switch which {
        case .vote(let line): GradeVoteSheet(line: line, name: block.lineTitle(line), canVote: journal.done.contains(line.id) || journal.projects.contains(line.id), store: votes)
        case .comments(let line): LineCommentsSheet(line: line, title: block.lineTitle(line), blockId: block.id, comments: comments(of: line.id), store: comments)
            .task { await comments.load(blockId: block.id) }
        case .videos(let of): LineVideosSheet(of: of, links: links(of: of.line?.id), store: links) { swap(.addVideo(of)) }
            .task { await links.load(blockId: block.id) }
        case .addVideo(let of): AddVideoSheet(of: of, blockId: block.id, store: links) { swap(.videos(of)) }
        case .aspect(let photo): OrientationVoteSheet(store: votes, blockId: block.id, photos: block.stoneFaces.withPhoto.count, photoIndex: photo)
        case .delete:
            ConfirmSheet(title: L("¿Borrar «%@»?", stoneName(block.name)), text: L("Esta acción no se puede deshacer."), confirm: L("Borrar")) { host.onDelete?() }
        }
    }
}
