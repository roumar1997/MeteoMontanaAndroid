import Shared
import SwiftUI

/// En qué sector está la piedra: tocar uno lo manda a revisar.
struct AssignSectorSheet: View {
    let block: Block
    let school: School
    let sectors: [Block]
    /// `true` = guardado en el móvil hasta que haya cobertura.
    let onSent: (Bool) -> Void
    @StateObject private var sending = ProposalSending()

    var body: some View {
        let options = sectors.filter { $0.id != block.sectorBlockId }
        FloatingSheet(title: L("block_detail_pickers_v2_elegir_sector"), subtitle: stoneName(block.name)) {
            SheetNote(L(options.isEmpty ? "block_detail_pickers_v2_esta_escuela_solo_tiene_este" : "block_detail_pickers_v2_el_admin_revisara_la_propuesta"))
            ForEach(options, id: \.id) { s in
                SheetAction(icon: "square.dashed", label: s.placeName, action: { assign(s.id) }).disabled(sending.busy)
            }
            if sending.busy { SheetNote(L("pr_sending")) }
            if let error = sending.error {
                Text(error).font(.system(size: 13.5)).foregroundStyle(Cumbre.bad).fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private func assign(_ sectorId: String) {
        let request = ContributionRequest(
            type: "ASSIGN_SECTOR", name: nil, lat: block.lat, lon: block.lon, notes: nil, description: nil, proposedLat: nil, proposedLon: nil,
            correctionReason: nil, targetBlockId: block.id, targetLineId: nil, sectorBlockId: sectorId, photoUrl: nil, bloquesJson: nil,
            topoLinesJson: nil, discipline: nil, geometry: nil, path: nil, direction: nil, orientationsJson: nil, clientKey: nil, baseLineIds: nil)
        sending.send(request, schoolId: school.id, schoolName: school.name, done: onSent)
    }
}
