import CoreLocation
import Shared
import SwiftUI

// Lo que se abre encima de la ficha de una escuela, y lo que hace cada cosa. Gemelo de `SchoolDetailSheets.kt`.

struct SchoolDetailSheets: ViewModifier {
    let screen: SchoolDetailView

    func body(content: Content) -> some View {
        let s = screen
        content
            .sheet(item: s.sheets(.sheet)) { which in s.sheetContent(which) }
            .fullScreenCover(item: s.sheets(.cover)) { which in s.sheetContent(which) }
            // La piedra se apila: se vuelve también con el gesto de deslizar desde el borde.
            .navigationDestination(isPresented: s.stoneOpen) {
                StoneStop(sheet: s.sheet) { s.sheetContent($0).environment(\.schoolRestrictions, s.restrictions.ui) }
                    .toolbar(.hidden, for: .navigationBar)
                    .onDisappear { s.guide.refreshJournal(schoolId: s.school.id) }
                    .sheet(isPresented: Binding(get: { s.editSent != nil }, set: { if !$0 { s.editSent = nil } })) {
                        ProposalSentSheet(queued: s.editSent == true, onMyProposals: {
                            s.editSent = nil
                            s.after { s.sheet = nil; s.after { s.showsProposals = true } }
                        }) { s.editSent = nil }
                    }
            }
            .sheet(isPresented: s.$finder.showSheet) {
                SchoolPhotoSheet(finder: s.finder, schoolName: s.school.name) { lineId in
                    s.finder.cancel()
                    s.after { if let found = s.data.resolve(lineId) { s.open(found.stone, line: found.line) } }
                }
            }
            .fullScreenCover(item: s.$following) { a in
                ApproachFollowView(approach: a, schoolName: s.school.name, isAdmin: s.data.isAdmin) { s.approaches.reload(schoolId: s.school.id) }
            }
            .sheet(isPresented: Binding(get: { s.photoProblem != nil }, set: { shown in
                guard !shown else { return }
                s.photoProblem = nil
                // La última no valía; se puede elegir otra y las de antes siguen ahí.
                s.backToPhotos()
            })) {
                FloatingSheet(title: L("pr_photo_bad")) { SheetNote(s.photoProblem ?? "") }
            }
            .onReceive(s.shooter.$shot.compactMap { $0 }) { _ in DispatchQueue.main.async { if let taken = s.shooter.take() { s.use(taken) } } }
            .onChange(of: s.shooter.cancelled) { _, _ in s.backToPhotos() }
            .cameraDeniedSheet(s.$shooter.denied) { s.backToPhotos() }
            .onChange(of: s.shooter.unreadable) { _, bad in if bad { s.shooter.unreadable = false; s.photoProblem = L("pr_photo_unreadable") } }
            .navigationDestination(isPresented: s.$showsProposals) { MyProposalsView() }
            // «Aquí» se marca dentro del chat: al volver, el icono y el chip tienen que saberlo.
            .onChange(of: s.showsChat) { _, open in if !open { Task { await s.presence.load(quiet: true) } } }
            .navigationDestination(isPresented: s.$showsChat) { PlaceChatView(schoolId: s.school.id, schoolName: s.school.name) }
            .navigationDestination(isPresented: Binding(get: { s.chatWith != nil }, set: { if !$0 { s.chatWith = nil } })) {
                if let person = s.chatWith { ChatView(otherUid: person.uid, otherName: person.name) }
            }
            .onChange(of: s.vm.ofertaFotos?.urls.count) { _, count in
                guard count != nil, let offer = s.vm.ofertaFotos else { return }
                s.vm.ofertaFotos = nil
                s.after { s.sheet = .offlinePhotos(offer) }
            }
    }
}

fileprivate extension SchoolSheet {
    enum Place { case sheet, cover, page }
    var place: Place {
        switch self {
        case .stone, .editLines, .stoneForm: return .page
        case .share: return .cover
        default: return .sheet
        }
    }
}

/// La ficha de una piedra, su editor o una nueva. Guarda la que está abierta: al volver, `sheet` ya es nil y la página se quedaría
/// en blanco mientras se desliza.
private struct StoneStop<Page: View>: View {
    let sheet: SchoolSheet?
    @ViewBuilder let page: (SchoolSheet) -> Page
    @State private var last: SchoolSheet?
    var body: some View {
        ZStack { if let shown = open ?? last { page(shown).id(shown.id) } }
            .onAppear { last = open }
            .onChange(of: open?.id) { _, _ in if let open { last = open } }
    }
    private var open: SchoolSheet? { sheet?.place == .page ? sheet : nil }
}

extension SchoolDetailView {
    private var container: IosDependencyContainer { AppDependencies.shared.container }
    private var sectors: [Block] { data.blocks.filter { $0.type.uppercased() == "ZONE" } }

    /// Una hoja no puede abrirse mientras se cierra otra.
    func after(_ what: @escaping () -> Void) { DispatchQueue.main.asyncAfter(deadline: .now() + 0.45, execute: what) }

    /// La ficha de una piedra, crearla y editarla se apilan en la navegación, con la barra de pestañas a la vista; compartir tapa la
    /// pantalla; lo demás sube desde abajo.
    fileprivate func sheets(_ place: SchoolSheet.Place) -> Binding<SchoolSheet?> {
        Binding(get: { sheet.flatMap { $0.place == place ? $0 : nil } }, set: { next in
            if next != nil { sheet = next; return }
            guard let closed = sheet, closed.place == place else { return }
            sheet = nil
            switch closed {
            // Sin elegir otra, se vuelve a las fotos que ya había.
            case .stonePhoto: if !stone.shots.isEmpty { backToPhotos() } else if stone.editor != nil { backToStone() } else { closeProposal() }
            // Cerrar la hoja no pierde las fotos: al volver a «Piedra» siguen ahí.
            case .stonePhotos: if stone.editor != nil { backToStone() } else { closeProposal(keepingPhotos: true) }
            // Ninguna de esas: puede que el sitio no esté bien puesto.
            case .same(let at, _): after { placing.start(.stone, at: at) }
            case .placeDetails(_, let at): changingPlace = (closed, at)
            default: break
            }
        })
    }

    /// Las fotos elegidas hasta ahora; sin ninguna, elegir la primera.
    fileprivate func backToPhotos() { after { if sheet == nil, !placing.onMap { sheet = stone.shots.isEmpty ? .stonePhoto : .stonePhotos } } }

    /// Se había vuelto a las fotos con la piedra a medio rellenar: cerrar la hoja vuelve a ella.
    private func backToStone() { after { if sheet == nil { go(stone.withPhotos(blocks: data.blocks)) } } }

    fileprivate var stoneOpen: Binding<Bool> {
        Binding(get: { sheet?.place == .page }, set: { open in
            guard !open, let closed = sheet, closed.place == .page else { return }
            sheet = nil
            // Se ha ido sin pasar por la flecha (tocando otra vez la pestaña): el borrador ya está guardado, y se deja de proponer.
            if case .stoneForm = closed { closeProposal() }
        })
    }

    func swap(_ next: SchoolSheet) { sheet = nil; after { sheet = next } }

    /// La piedra tal y como está ahora: la hoja puede llevar un rato abierta.
    private func fresh(_ b: Block) -> Block { data.blocks.first { $0.id == b.id } ?? b }

    @ViewBuilder func sheetContent(_ which: SchoolSheet) -> some View {
        switch which {
        case .offline: OfflineSheet(school: school, vm: vm)
        case .grade: SchoolGradeSheet(blocks: data.blocks, model: guide) { b, line in swap(.stone(b, line: line)) }
        case .layers: SchoolLayersSheet(state: map)
        case .aspect:
            SchoolAspectSheet(counts: data.aspectCounts, selected: data.aspect, shown: shown.filter(\.isStone).count) { data.aspect = $0 }
        case .people:
            PresencePeopleSheet(people: presence.people, myUid: presence.myUid) { p in
                sheet = nil
                after { chatWith = PersonTarget(uid: p.uid, name: p.shownName) }
            }
        case .approaches:
            ApproachListSheet(loader: approaches, schoolId: school.id, isAdmin: data.isAdmin) { a in follow(a) }
        case .search:
            SchoolViaSearchSheet(blocks: data.blocks) { b, line in
                sheet = nil
                after {
                    if b.isStone { open(b, line: line) } else { tab = .map; map.tap(b, blocks: data.blocks) }
                }
            }
        case .help: HelpSheet(topicKey: "detail")
        case .more:
            SchoolMoreSheet(school: school, alert: vm.processionaryAlertActive, hasApproaches: !approaches.approaches.isEmpty,
                            onChat: { sheet = nil; after { showsChat = true } }, onHelp: { sheet = nil; after { help() } }, onSheet: swap)
        case .share: SchoolSharePage(school: school, forecast: vm.forecast) { sheet = nil }
        case .processionary:
            ProcessionaryInfoSheet(vm: vm, onConfirm: { vm.confirmProcessionary(schoolId: school.id) },
                                   onRetract: { vm.retractProcessionary(schoolId: school.id) },
                                   onActiveNow: { vm.reportProcessionaryActiveNow(schoolId: school.id) },
                                   onClearActiveNow: { vm.clearProcessionaryActiveNow(schoolId: school.id) })
        case .restrictions:
            if let ui = restrictions.ui { RestrictionsSheet(items: ui.restrictions.active, blocks: ui.blocks) }
        case .propose: ProposeChooseSheet(schoolId: school.id) { propose($0) }
        case .day(let day): if let f = vm.forecast { DayDetailView(forecast: f, place: school.name, day: day) }
        case .offlinePhotos(let offer):
            OfflinePhotosSheet(offer: offer) { sheet = nil; Task { await vm.descargarFotosOffline(offer, schoolId: school.id) } }
        case .place, .stone, .editLines, .assignSector, .manage, .delete: stoneContent(which)
        case .placeDetails, .stonePhoto, .stonePhotos, .stoneForm, .same, .fix, .fixSchool, .placeName, .schoolName, .schoolStyle, .sent: proposalContent(which)
        }
    }

    // MARK: - Piedras, sectores y parkings

    @ViewBuilder private func stoneContent(_ which: SchoolSheet) -> some View {
        switch which {
        case .place(let b):
            SchoolPlaceSheet(place: fresh(b), blocks: data.blocks, user: user, hours: sectorHours.sectors?.first { $0.sectorId == b.id },
                             approach: approaches.approach(to: b.id), state: map, onFollow: { a in follow(a) },
                             edits: PlaceEdits(direct: data.isAdmin, onName: { swap(data.isAdmin ? .manage(b) : .placeName(b)) },
                                               onMove: { if data.isAdmin { startMoving(b) } else { sheet = nil; tab = .map; placing.move(b) } },
                                               onDelete: data.isAdmin ? { swap(.delete(b)) } : nil))
        case .stone(let b, let line):
            StonePage(block: fresh(b), school: school.name, rock: school.rockType, sector: sectors.first { $0.id == fresh(b).sectorBlockId }?.name, openLine: line,
                      matching: guide.stoneFilter.picksLines ? Set(b.lines.filter { guide.stoneFilter.matches(block: b, line: $0) }.map(\.id)) : nil,
                      host: StoneHost(onEdit: { sheet = .editLines(b, line: $0) }, onSector: sectors.isEmpty ? nil : { swap(.assignSector(b)) },
                                      onDelete: data.isAdmin ? { sheet = nil; delete(b) } : nil,
                                      onShowOnMap: { sheet = nil; after { showOnMap(b.id) } }, onRated: { Task { await reloadStones() } }))
        case .editLines(let b, let line, let photos, let resuming):
            // Al acabar, se envíe o no, se sigue en la ficha de la piedra.
            EditStonePage(block: fresh(b), schoolName: school.name, line: line, photos: photos, resuming: resuming, context: contextMarkers, onClose: { sheet = .stone(b, line: line) }) { queued in
                closeProposal()
                // Si mientras se enviaba se ha salido de la piedra, no se vuelve a meter a nadie en ella.
                if case .editLines = sheet {
                    sheet = .stone(b, line: line)
                    editSent = queued
                } else { ErrorPresenter.shared.show(L(queued ? "pr_queued" : "pr_sent"), error: false) }
                Task { await reloadStones() }
            }
        case .assignSector(let b):
            AssignSectorSheet(block: fresh(b), school: school, sectors: sectors) { sent(queued: $0) }
        case .manage(let b):
            BlockManageSheet(block: fresh(b), onMove: { startMoving($0) }, onDone: { sheet = nil; Task { await reloadStones() } })
        case .delete(let b):
            ConfirmSheet(title: L("¿Borrar «%@»?", b.placeName), text: L("Esta acción no se puede deshacer."), confirm: L("Borrar")) { delete(b) }
        default: EmptyView()
        }
    }

    private var contextMarkers: [CumbreMarker] {
        SchoolMarkers.of(school: school, visible: data.blocks, all: data.blocks) + (user.map { [SchoolMarkers.user($0, heading: nil)] } ?? [])
    }

    private func follow(_ a: Approach) { sheet = nil; after { following = a } }

    private func startMoving(_ b: Block) { sheet = nil; tab = .map; placing.move(b, direct: true) }

    private func delete(_ b: Block) {
        Task {
            await reporting(L("error_unknown")) { try await container.deleteBlock.invoke(blockId: b.id) }
            await reloadStones()
        }
    }

    // MARK: - Proponer

    @ViewBuilder private func proposalContent(_ which: SchoolSheet) -> some View {
        switch which {
        case .placeDetails(let kind, let at):
            PlaceDetailsSheet(kind: kind, at: at, school: school, name: $placeName, notes: $placeNotes, onChangePlace: { changePlace(from: at) }) { sent(queued: $0) }
        case .stoneForm:
            if let editor = stone.editor {
                StoneEditorPage(editor: editor, sectors: sectors, context: contextMarkers, onChangePlace: { changePlace(from: editor.place) },
                                onBackToPhotos: { go(stone.backToPhotos()) },
                                onClose: { sheet = nil; closeProposal() }) { queued in
                    stone.sent()
                    sent(queued: queued, stone: true)
                }
            }
        case .stonePhoto:
            StonePhotoSheet(onCamera: { sheet = nil; after { shooter.camera() } }, onGallery: { sheet = nil; after { shooter.gallery() } },
                            onWithout: stone.shots.isEmpty ? { go(stone.withoutPhoto()) } : nil)
        case .stonePhotos:
            StonePhotosSheet(photos: stone.shots.map(\.image), inUse: stone.shotsInUse, onRemove: { i in
                stone.remove(i)
                if stone.shots.isEmpty { swap(.stonePhoto) }
            }, onAnother: { swap(.stonePhoto) }) { go(stone.withPhotos(blocks: data.blocks)) }
        case .same(let at, let stones):
            SameStoneSheet(at: at, stones: stones, onThis: { s in
                let taken = stone.shots
                closeProposal()
                swap(.editLines(s, line: nil, photos: taken))
            }) { go(stone.itIsAnother()) }
        case .fix(let b):
            FixSheet(block: b, onMove: { sheet = nil; placing.move(b) }, onLines: { closeProposal(); swap(.editLines(b, line: nil)) }) { swap(.placeName(b)) }
        case .fixSchool:
            FixSchoolSheet(name: school.name, onMove: { sheet = nil; placing.move(school) }, onName: { swap(.schoolName) }) { swap(.schoolStyle) }
        case .placeName(let b): NameSheet(school: school, block: b) { sent(queued: $0) }
        case .schoolName: NameSheet(school: school) { sent(queued: $0) }
        case .schoolStyle: SchoolStyleSheet(school: school) { sent(queued: $0) }
        case .sent(let queued, let isStone):
            ProposalSentSheet(queued: queued, onAnother: isStone ? { go(stone.another()) } : nil, onMyProposals: { sheet = nil; after { showsProposals = true } }) { sheet = nil }
        default: EmptyView()
        }
    }

    private func propose(_ choice: ProposeChoice) {
        placeName = ""; placeNotes = ""; changingPlace = nil
        switch choice {
        case .resume(let id):
            guard let draft = StoneDraftStore.load(.new(id: id)) else { return }
            go(stone.resume(draft, id: id))
        case .stone: go(stone.start())
        case .parking: sheet = nil; placing.start(.parking)
        case .sector: sheet = nil; placing.start(.sector)
        case .correct: sheet = nil; placing.correct()
        case .mine: sheet = nil; after { showsProposals = true }
        }
    }

    /// Lo que toca ahora con la piedra nueva.
    func go(_ next: StoneProposal.Next) {
        switch next {
        case .placeByHand(let at, let photo): sheet = nil; placing.start(.stone, at: at, photo: photo)
        case .photo: show(.stonePhoto)
        case .photos: show(.stonePhotos)
        case .same(let at, let stones): show(.same(at, stones))
        case .form: show(.stoneForm)
        }
    }

    /// Se llega desde el mapa, desde otra hoja o desde la cámara, que todavía se está cerrando.
    private func show(_ next: SchoolSheet) {
        placing.leaveMap()
        if sheet != nil { return swap(next) }
        let open = { sheet = next }
        Presenting.whenFree(show: { _ in open() }, giveUp: open)
    }

    /// «Seguir» con el sitio ya señalado.
    func placingNext() {
        // Con el mapa aún frenando, lo último apuntado se queda corto.
        if placing.pinned, let now = map.centerOfScreen, let zoom = map.map?.zoomLevel { placing.pointAt(now, zoom: zoom) }
        guard let at = placing.pin, placing.close else { return }
        changingPlace = nil
        switch placing.step {
        case .place(.stone):
            go(stone.placed(at, blocks: data.blocks))
        case .place(let kind): sheet = .placeDetails(kind, at)
        case .move(let target): move(target, to: at)
        case .none, .pickTarget: break
        }
    }

    /// Otra foto de la piedra; tras cada una se pregunta si empezar ya o añadir más. Una hecha lejos de aquí vale, pero su sitio no.
    func use(_ taken: StoneShot) {
        tab = .map
        go(stone.add(taken.seen(from: school)))
    }

    /// Volver al mapa a cambiar el sitio, sin perder nada de lo escrito.
    private func changePlace(from at: CLLocationCoordinate2D) {
        guard let open = sheet else { return }
        changingPlace = (open, at)
        sheet = nil
        // Una colocada por su foto no ha pasado por el mapa.
        if case .stoneForm = open { placing.start(.stone, at: at) }
    }

    /// Cancelar el cambio de sitio vuelve a lo que se estaba rellenando; si no se rellenaba nada, se deja de proponer, sin
    /// tirar las fotos.
    func cancelPlacing() {
        guard let back = changingPlace else { return closeProposal(keepingPhotos: true) }
        changingPlace = nil
        if case .stoneForm = back.sheet { return show(back.sheet) }
        placing.tapMap(back.from)
        sheet = back.sheet
    }

    private func closeProposal(sent: Bool = false, keepingPhotos: Bool = false) {
        placing.stop(sent: sent)
        changingPlace = nil
        stone.close(keepingPhotos: keepingPhotos)
        // La página de la piedra se está yendo: sin ella se quedaría en blanco mientras se desliza.
        let gone = stone.editor
        after { stone.drop(gone) }
    }

    private func move(_ target: SchoolPlacing.Target, to at: CLLocationCoordinate2D) {
        if target.direct, let block = target.block {
            placing.busy = true
            Task {
                let moved = await reporting(L("pr_send_error")) { try await container.updateBlock.invoke(blockId: block.id, req: blockMoveRequest(block, to: at)) }
                placing.busy = false
                guard moved != nil else { return }
                placing.stop(sent: true)
                await reloadStones()
            }
        } else {
            moving.send(proposal("POSITION_CORRECTION", at: target.from, name: target.name, newPlace: at, targetId: target.block?.id), schoolId: school.id, schoolName: school.name) { sent(queued: $0) }
        }
    }

    private func sent(queued: Bool, stone isStone: Bool = false) {
        closeProposal(sent: true)
        swap(.sent(queued: queued, stone: isStone))
        Task { await reloadStones() }
    }

}

/// La escuela ya está guardada; ¿bajar también sus fotos?
struct OfflinePhotosSheet: View {
    let offer: OfertaFotosOffline
    let onDownload: () -> Void
    var body: some View {
        FloatingSheet(title: L("fotos_offline_dialogs_guardar_tambien_las_fotos")) {
            SheetNote(L("fotos_offline_dialogs_v2_la_escuela_ya_esta_guardada", offer.urls.count, offer.pesoTexto))
        } footer: {
            WideButton(L("fotos_offline_dialogs_v2_descargar"), action: onDownload)
        }
    }
}
