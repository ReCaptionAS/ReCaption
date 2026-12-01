// Nová verze pro iPhone (jako kontrola nové verze na Androidu, UpdateCheck): Codemagic dává vedle balíčku do vydání
// ostrého vydání ios soubor ios-verze.txt s číslem sestavení (od 1. 12. 2026 iPhone jen v ostré, dřív ios-zkusebni).
// Aplikace nahraná přes Sideloadly se sama aktualizovat nedá, proto Domů jen ukáže „Nová verze“ s odkazem na průvodce
// (stáhnout a nahrát znovu; přes SideStore se nabídne sama). Nejvýš jednou za hodinu.

import Foundation

@MainActor
final class NovaVerze: ObservableObject {
    static let shared = NovaVerze()
    static let navod = URL(string: "https://recaption.pages.dev/pruvodce.html#tv=lg&na=iphone&k=0")!
    private static let adresa = URL(string: "https://recaption.pages.dev/d/ios/ios-verze.txt")!

    /// Číslo novějšího sestavení, je-li ke stažení; nil = aktuální / nevíme.
    @Published private(set) var nova: Int?
    private var zjistenoV: Date?

    private static var moje: Int {
        Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "") ?? 0
    }

    func zjistit() {
        // nepodepsané sestavení ze zkoušky (číslo 1) se nehlásí; nejvýš jednou za hodinu
        // z TestFlightu / App Storu aktualizuje obchod – návod na nové nahrání se neukazuje (Obchod.swift)
        guard !Obchod.zObchodu else { return }
        guard Self.moje > 1, !ProcessInfo.processInfo.arguments.contains("-zkouska") else { return }
        if let z = zjistenoV, Date().timeIntervalSince(z) < 3600 { return }
        zjistenoV = Date()
        Task { @MainActor [weak self] in
            var req = URLRequest(url: Self.adresa)
            req.cachePolicy = .reloadIgnoringLocalCacheData
            req.timeoutInterval = 10
            guard let stazeno = try? await URLSession.shared.data(for: req),
                  let text = String(data: stazeno.0, encoding: .utf8),
                  let cislo = Int(text.trimmingCharacters(in: .whitespacesAndNewlines)) else { return }
            self?.nova = cislo > Self.moje ? cislo : nil
            Zaznam.pis("UPD|server \(cislo) · moje \(Self.moje)")
        }
    }
}
