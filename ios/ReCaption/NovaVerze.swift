// Nová verze pro iPhone (jako kontrola nové verze na Androidu, UpdateCheck): Codemagic dává vedle balíčku do vydání
// ios-zkusebni soubor ios-verze.txt s číslem sestavení. Aplikace nahraná přes Sideloadly se sama aktualizovat nedá,
// proto Domů jen ukáže „Nová verze“ s odkazem na návod (stáhnout a nahrát znovu). Nejvýš jednou za hodinu.

import Foundation

@MainActor
final class NovaVerze: ObservableObject {
    static let shared = NovaVerze()
    static let navod = URL(string: "https://recaption.pages.dev/iphone-test")!
    private static let adresa = URL(string: "https://recaption.pages.dev/d/ios-zkusebni/ios-verze.txt")!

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
