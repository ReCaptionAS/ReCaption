// Statistika a Historie (jako ⚙ → Čtení a překlad na Androidu): počet přeložených titulků (uložený, Vynulovat statistiku)
// a historie posledních 200 titulků originál → překlad jen v paměti (core/SubtitleHistory: stejný originál hned po sobě
// se nepřidá znovu, nejnovější nahoře). Plní je Ps5Model při ukázání titulku v TV. Texty ze společných textů.

import SwiftUI
import Jadro

@MainActor
final class Historie: ObservableObject {
    static let shared = Historie()

    struct Polozka: Identifiable {
        let id: Int
        let cas: Date
        let original: String
        let preklad: String
    }

    static let max = 200
    private static let klicPocet = "stat_titulky"

    @Published private(set) var polozky: [Polozka] = []   // nejnovější první
    @Published private(set) var pocet = UserDefaults.standard.integer(forKey: klicPocet)
    private var dalsi = 0

    /// Ukázaný titulek (volá Ps5Model).
    func pridat(original: String, preklad: String) {
        guard !preklad.isEmpty else { return }
        pocet += 1
        UserDefaults.standard.set(pocet, forKey: Self.klicPocet)
        if let posledni = polozky.first, posledni.original == original { return }
        dalsi += 1
        polozky.insert(Polozka(id: dalsi, cas: Date(), original: original, preklad: preklad), at: 0)
        if polozky.count > Self.max { polozky.removeLast(polozky.count - Self.max) }
    }

    func smazat() { polozky = [] }

    func vynulovat() {
        pocet = 0
        UserDefaults.standard.set(0, forKey: Self.klicPocet)
    }
}

/// Část Nastavení: Statistika (počet), Historie ›, Vynulovat statistiku.
struct StatistikaSekce: View {
    @ObservedObject private var h = Historie.shared
    @State private var hotovo = false

    private func t(_ k: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: k) }

    var body: some View {
        Section(t("t_stats")) {
            HStack {
                Text(t("t_lines"))
                Spacer()
                Text("\(h.pocet)").foregroundColor(.secondary)
            }
            NavigationLink(t("m_history"), destination: HistorieScreen())
            Button(hotovo ? t("t_cleared") : t("t_reset_stats")) { h.vynulovat(); hotovo = true }
                .foregroundColor(.secondary)
        }
    }
}

struct HistorieScreen: View {
    @ObservedObject private var h = Historie.shared

    private func t(_ k: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: k) }

    private static let format: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "HH:mm:ss"
        return f
    }()

    var body: some View {
        List {
            if h.polozky.isEmpty {
                Text(t("h_empty")).foregroundColor(.secondary)
            }
            ForEach(h.polozky.prefix(100)) { p in
                VStack(alignment: .leading, spacing: 4) {
                    Text(Self.format.string(from: p.cas)).font(.caption).foregroundColor(.secondary)
                    Text(p.preklad).font(.body)
                    if !p.original.isEmpty, p.original != p.preklad {
                        Text(p.original).font(.footnote).foregroundColor(.secondary)
                    }
                }
                .padding(.vertical, 2)
            }
        }
        .navigationTitle(t("m_history"))
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                if !h.polozky.isEmpty { Button(t("h_clear")) { h.smazat() } }
            }
        }
    }
}
