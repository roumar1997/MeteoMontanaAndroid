import FirebaseFirestore
import FirebaseAuth
import Foundation
import Shared

/// Firestore no vuelve a avisar tras un error: se escucha otra vez a los pocos segundos, o el chat se quedaría parado.
private final class ReconnectingListener: NSObject, IosChatListener {
    private let listen: (@escaping () -> Void) -> ListenerRegistration
    private var registration: ListenerRegistration?
    private var removed = false

    init(_ listen: @escaping (@escaping () -> Void) -> ListenerRegistration) {
        self.listen = listen
        super.init()
        start()
    }

    private func start() {
        guard !removed else { return }
        registration = listen { [weak self] in
            DispatchQueue.main.asyncAfter(deadline: .now() + 5) { self?.start() }
        }
    }

    func remove() {
        removed = true
        registration?.remove()
    }
}

/// Implementación Swift del bridge `IosSchoolChatBridge` (Kotlin iosMain) con
/// FirebaseFirestore. Colección `school_chats/{schoolId}/messages`, sin
/// comprobación de participantes (ver `firestore.rules`) — a diferencia de
/// `ChatBridge`, no hay documento de conversación que actualizar ni contador
/// de no leídos: es un tablón abierto, no una lista de chats.
final class SchoolChatBridge: NSObject, IosSchoolChatBridge {

    private lazy var db = Firestore.firestore()

    private func millis(_ any: Any?) -> Int64 {
        guard let ts = any as? Timestamp else { return -1 }
        return Int64(ts.dateValue().timeIntervalSince1970 * 1000)
    }

    func observeMessages(schoolId: String, limit: Int32, onChange: @escaping ([IosSchoolMsgDto]) -> Void) -> IosChatListener {
        var received = false
        return ReconnectingListener { [self] onError in
            db.collection("school_chats").document(schoolId).collection("messages")
                .order(by: "createdAt")
                .limit(toLast: Int(limit))
                .addSnapshotListener { snap, _ in
                    guard let snap else {
                        // Sin nada recibido, se deja de cargar; con mensajes en pantalla, se quedan.
                        if !received { onChange([]) }
                        onError()
                        return
                    }
                    received = true
                    onChange(snap.documents.map { doc in
                        let d = doc.data()
                        return IosSchoolMsgDto(
                            id: doc.documentID,
                            fromUid: d["fromUid"] as? String ?? "",
                            text: d["text"] as? String ?? "",
                            createdAtMillis: self.millis(d["createdAt"]),
                            replyToId: d["replyToId"] as? String,
                            replyText: d["replyText"] as? String,
                            replyFromUid: d["replyFromUid"] as? String)
                    })
                }
        }
    }

    func sendMessage(schoolId: String, text: String, replyToId: String?, replyText: String?, replyFromUid: String?,
                     completion: @escaping (String?) -> Void) {
        guard let me = Auth.auth().currentUser?.uid else { completion(L("No hay sesión")); return }
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed.count <= 500 else { completion(L("Mensaje vacío o muy largo")); return }
        var data: [String: Any] = ["fromUid": me, "text": trimmed, "createdAt": Timestamp(date: Date())]
        if let replyToId {
            data["replyToId"] = replyToId
            data["replyText"] = replyText
            data["replyFromUid"] = replyFromUid
        }
        db.collection("school_chats").document(schoolId).collection("messages")
            .addDocument(data: data) { err in completion(err?.localizedDescription) }
    }
}
