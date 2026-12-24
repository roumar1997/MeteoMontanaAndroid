import CoreLocation
import Shared
import SwiftUI

// Lo que se abre encima de la ficha de una escuela, y lo que hace cada cosa. Gemelo de `SchoolDetailSheets.kt`.

struct SchoolDetailSheets: ViewModifier {
    let screen: SchoolDetailView

    func body(content: Content) -> some View {
        let s = screen
        content
            .sheet(item: s.sheets(stone: false)) { which in s.sheetContent(which) }
            .fullScreenCover(item: s.sheets(stone: true), onDismiss: { s.guide.refreshJournal(schoolId: s.school.id) }) { which in s.sheetContent(which) }
            .sheet(isPresented: s.$finder.showSheet) {
                SchoolPhotoSheet(finder: s.finder, schoolName: s.school.name) { lineId in
                    s.finder.cancel()
                    s.after { if let found = s.data.resolve(lineId) { s.open(found.stone, line: found.line) } }
                }
            }
            .sheet(isPresented: s.$presence.askingPrivacy) { HerePrivacySheet { s.presence.acceptPrivacy() } }
            .fullScreenCover(item: s.$following) { a in
                ApproachFollowView(approach: a, schoolName: s.school.name, isAdmin: s.data.isAdmin) { s.approaches.reload(schoolId: s.school.id) }
            }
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

extension SchoolDetailView {
    private var container: IosDependencyContainer { AppDependencies.shared.container }
    private var sectors: [Block] { data.blocks.filter { $0.type.uppercased() == "ZONE" } }

    /// Una hoja no puede abrirse mientras se cierra otra.
    func after(_ what: @escaping () -> Void) { DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: what) }

    /// La ficha de la piedra tapa la pantalla entera; lo demás sube desde abajo.
    fileprivate func sheets(stone: Bool) -> Binding<SchoolSheet?> {
        func mine(_ s: SchoolSheet) -> Bool { if case .stone = s { return stone } else { return !stone } }
        return Binding(get: { sheet.flatMap { mine($0) ? $0 : nil } }, set: { next in if next != nil || sheet.map(mine) == true { sheet = next } })
    }

    private func swap(_ next: SchoolSheet) { sheet = nil; after { sheet = next } }

    /// La piedra tal y como está ahora: la hoja puede llevar un rato abierta.
    private func fresh(_ b: Block) -> Block { data.blocks.first { $0.id == b.id } ?? b }

    @ViewBuilder func sheetContent(_ which: SchoolSheet) -> some View {
        switch which {
        case .menu:
            SchoolMenuSheet(school: school, vm: vm, presence: presence, approaches: approaches.approaches.count,
                            onChat: { after { showsChat = true } },
                            onSheet: { next in if let next { swap(next) } else { sheet = nil } },
                            onShare: { after { if let f = vm.forecast { shareItems([conditionsShareSummary(f)]) } } },
                            onHelp: {
                                sheet = nil
                                after { if !GuideStore.shared.startScreenAndTab(screen: "detail", tab: tab.guideKey) { sheet = .help } }
                            })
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
        case .processionary:
            ProcessionaryInfoSheet(vm: vm, onConfirm: { vm.confirmProcessionary(schoolId: school.id) },
                                   onRetract: { vm.retractProcessionary(schoolId: school.id) },
                                   onActiveNow: { vm.reportProcessionaryActiveNow(schoolId: school.id) },
                                   onClearActiveNow: { vm.clearProcessionaryActiveNow(schoolId: school.id) })
        case .restrictions:
            if let ui = restrictions.ui { RestrictionsSheet(items: ui.restrictions.active, blocks: ui.blocks) }
        case .propose: ProposeChooseSheet(hasDraft: draft != nil) { propose($0) }
        case .day(let day): DayDetailView(day: day, allHours: vm.forecast?.hours ?? [])
        case .offlinePhotos(let offer):
            OfflinePhotosSheet(offer: offer) { sheet = nil; Task { await vm.descargarFotosOffline(offer) } }
        case .place, .stone, .editLines, .assignSector, .manage, .delete: stoneContent(which)
        case .placeDetails, .stoneForm, .schoolName, .schoolStyle, .sent: proposalContent(which)
        }
    }

    // MARK: - Piedras, sectores y parkings

    @ViewBuilder private func stoneContent(_ which: SchoolSheet) -> some View {
        switch which {
        case .place(let b):
            SchoolPlaceSheet(place: fresh(b), blocks: data.blocks, user: user, hours: sectorHours.sectors?.first { $0.sectorId == b.id },
                             approach: approaches.approach(to: b.id), state: map, onFollow: { a in follow(a) },
                             admin: data.isAdmin ? PlaceAdmin(onMove: { startMoving(b) }, onEdit: { swap(.manage(b)) }, onDelete: { swap(.delete(b)) }) : nil)
        case .stone(let b, let line):
            StonePage(block: fresh(b), school: school.name, rock: school.rockType, sector: sectors.first { $0.id == fresh(b).sectorBlockId }?.name, openLine: line,
                      matching: guide.stoneFilter.picksLines ? Set(b.lines.filter { guide.stoneFilter.matches(block: b, line: $0) }.map(\.id)) : nil,
                      host: StoneHost(onEdit: { swap(.editLines(b)) }, onSector: sectors.isEmpty ? nil : { swap(.assignSector(b)) },
                                      onDelete: data.isAdmin ? { sheet = nil; delete(b) } : nil,
                                      onShowOnMap: { sheet = nil; after { showOnMap(b.id) } }, onRated: { Task { await reloadStones() } }))
        case .editLines(let b):
            EditLinesSheet(block: fresh(b), schoolId: school.id, focusVia: nil, contextMarkers: contextMarkers) { ok in finished(ok) }
        case .assignSector(let b):
            AssignSectorSheet(block: fresh(b), schoolId: school.id, sectors: sectors) { ok in finished(ok) }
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

    private func startMoving(_ b: Block) { sheet = nil; tab = .map; placing.move(b) }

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
            PlaceDetailsSheet(kind: kind, at: at, schoolId: school.id, name: $placeName, notes: $placeNotes, onChangePlace: { sheet = nil }) { sent(queued: $0) }
        case .stoneForm(let at):
            BoulderFormSheet(schoolId: school.id, coord: at, sectors: sectors, contextMarkers: contextMarkers, seedPhoto: seed?.image, seedAspect: seed?.aspect,
                             borrador: resuming ? draft : nil) { ok in
                seed = nil
                resuming = false
                placing.close()
                if ok { BoulderDraftStore.clear(schoolId: school.id) }
                draft = BoulderDraftStore.load(schoolId: school.id)
                finished(ok)
            }
        case .schoolName: SchoolNameSheet(school: school) { sent(queued: $0) }
        case .schoolStyle: SchoolStyleSheet(school: school) { sent(queued: $0) }
        case .sent(let queued): ProposalSentSheet(queued: queued) { sheet = nil }
        default: EmptyView()
        }
    }

    private func propose(_ choice: ProposeChoice) {
        placeName = ""; placeNotes = ""; seed = nil; resuming = false
        switch choice {
        case .resume:
            guard let draft else { return }
            resuming = true
            swap(.stoneForm(CLLocationCoordinate2D(latitude: draft.lat, longitude: draft.lon)))
        case .photo: sheet = nil; after { choosingPhoto = true }
        case .stone: sheet = nil; placing.start(.stone)
        case .parking: sheet = nil; placing.start(.parking)
        case .sector: sheet = nil; placing.start(.sector)
        case .position: sheet = nil; placing.correctPosition()
        case .name: swap(.schoolName)
        case .style: swap(.schoolStyle)
        }
    }

    /// «Seguir» con el sitio ya señalado.
    func placingNext() {
        guard let at = placing.pin else { return }
        switch placing.step {
        case .place(.stone): sheet = .stoneForm(at)
        case .place(let kind): sheet = .placeDetails(kind, at)
        case .move(let target): move(target, to: at)
        case .none, .pickTarget: break
        }
    }

    private func move(_ target: SchoolPlacing.Target, to at: CLLocationCoordinate2D) {
        if target.direct, let block = target.block {
            placing.busy = true
            Task {
                let moved = await reporting(L("pr_send_error")) { try await container.updateBlock.invoke(blockId: block.id, req: blockMoveRequest(block, to: at)) }
                placing.busy = false
                guard moved != nil else { return }
                placing.close()
                await reloadStones()
            }
        } else {
            moving.send(proposal("POSITION_CORRECTION", at: target.from, name: target.name, newPlace: at, targetId: target.block?.id), schoolId: school.id) { sent(queued: $0) }
        }
    }

    private func sent(queued: Bool) {
        placing.close()
        swap(.sent(queued: queued))
        Task { await reloadStones() }
    }

    private func finished(_ ok: Bool) { if ok { sent(queued: false) } else { sheet = nil } }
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
