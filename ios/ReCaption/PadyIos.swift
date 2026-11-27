// Pády a zamrznutí aplikace na iPhonu → automatické hlášení (jako CrashLog / ExitReasons na Androidu). Hlášení systému
// o pádu dodává MetricKit (Apple, bez cizích knihoven) při dalším spuštění; posílá se jen technický otisk chyby
// (HlaseniModel.automaticky → HlaseniIos.automatickyText): druh chyby, signál / výjimka a místa v kódu (knihovna + posun),
// bez jmen, adres, titulků a snímků. Od 27. 11. 2026, popis pro hráče pomoc/soukromi.md (#automaticke).

import Foundation
import MetricKit
import Jadro

final class PadyIos: NSObject, MXMetricManagerSubscriber, @unchecked Sendable {
    /// MetricKit si odběratele drží jen slabě – musí žít celou dobu aplikace.
    private static let shared = PadyIos()

    /// Spustit odběr (jednou při startu aplikace).
    private static var spusteno = false

    static func spustit() {
        guard !spusteno else { return }
        spusteno = true
        MXMetricManager.shared.add(shared)
        // na iOS 15+ i hlášení, která přišla, než se aplikace přihlásila k odběru
        if #available(iOS 15.0, *) {
            let dosud = MXMetricManager.shared.pastDiagnosticPayloads
            if !dosud.isEmpty { shared.zpracuj(dosud) }
        }
    }

    func didReceive(_ payloads: [MXDiagnosticPayload]) { zpracuj(payloads) }

    /// Jen zamrznutí delší než tohle se hlásí (kratší zaškobrtnutí nejsou chyba).
    private static let minZamrznutiS = 2.0

    private func zpracuj(_ payloads: [MXDiagnosticPayload]) {
        // systém vrací při každém spuštění i dřívější hlášení (pastDiagnosticPayloads) – zpracovat jen novější než minule,
        // jinak by se stejný starý pád posílal znovu každý den
        let d = UserDefaults.standard
        let minule = d.double(forKey: "pady_zpracovano")
        let nove = payloads.filter { $0.timeStampEnd.timeIntervalSince1970 > minule }
        guard !nove.isEmpty else { return }
        d.set(nove.map { $0.timeStampEnd.timeIntervalSince1970 }.max() ?? minule, forKey: "pady_zpracovano")
        var hlaseni: [(String, String)] = []
        for p in nove {
            for c in p.crashDiagnostics ?? [] {
                var r = "pád aplikace"
                if let s = c.signal { r += " · signál \(s)" }
                if let e = c.exceptionType { r += " · výjimka \(e)" }
                if let k = c.exceptionCode { r += " · kód \(k)" }
                if let t = c.terminationReason, !t.isEmpty { r += "\n" + String(t.prefix(200)) }
                hlaseni.append((HlaseniIos.shared.duvodPad, r + "\n" + Self.mista(c.callStackTree.jsonRepresentation())))
            }
            for h in p.hangDiagnostics ?? [] {
                let s = h.hangDuration.converted(to: .seconds).value
                guard s >= Self.minZamrznutiS else { continue }
                let r = "aplikace zamrzla na \(Int(s.rounded())) s"
                hlaseni.append((HlaseniIos.shared.duvodZamrznuti, r + "\n" + Self.mista(h.callStackTree.jsonRepresentation())))
            }
        }
        guard !hlaseni.isEmpty else { return }
        // pády napřed; odstup závažných chyb (HlaseniIos.smiZavazne) ohlídá, ať jich neodejde moc
        let serazena = hlaseni.filter { $0.0 == HlaseniIos.shared.duvodPad } + hlaseni.filter { $0.0 != HlaseniIos.shared.duvodPad }
        Task { @MainActor in
            // chvíli po startu, ať je aplikace načtená (typ TV) a síť připravená
            try? await Task.sleep(nanoseconds: 5_000_000_000)
            for (duvod, text) in serazena.prefix(3) {
                Zaznam.pis("CRASH|\(duvod) z hlášení systému")
                HlaseniModel.automaticky(duvod: duvod, appModel: Model.posledni, chyba: text)
            }
        }
    }

    /// Místa v kódu z hlášení systému (JSON stromu volání): vlákno, kde chyba nastala, nejvýš 30 řádků „knihovna +posun“.
    static func mista(_ json: Data) -> String {
        guard let koren = try? JSONSerialization.jsonObject(with: json) as? [String: Any],
              let stromy = koren["callStacks"] as? [[String: Any]], !stromy.isEmpty else { return "" }
        let vlakno = stromy.first { ($0["threadAttributed"] as? Bool) == true } ?? stromy[0]
        var radky: [String] = []
        var ramec = (vlakno["callStackRootFrames"] as? [[String: Any]])?.first
        while let r = ramec, radky.count < 30 {
            let knihovna = r["binaryName"] as? String ?? "?"
            let posun = (r["offsetIntoBinaryTextSegment"] as? NSNumber)?.int64Value ?? 0
            radky.append("at \(knihovna) +0x" + String(posun, radix: 16))
            ramec = (r["subFrames"] as? [[String: Any]])?.first
        }
        return radky.joined(separator: "\n")
    }
}
