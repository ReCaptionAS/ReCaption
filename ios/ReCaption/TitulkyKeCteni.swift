// Titulky ke čtení (jako ReadFeedActivity na Androidu): celá obrazovka jen s přeloženými replikami v pořadí, nejnovější dole
// a samo dolů, jména tučně, originál menším šedým (se zapnutým originálem v Titulkách). Jen v paměti (posledních 300), bez
// souboru – na Androidu se ukládá i do souboru, tady zatím ne. Vpravo nahoře ☾ černý displej.

import SwiftUI

@MainActor
final class CteniTitulku: ObservableObject {
    static let shared = CteniTitulku()

    struct Replika: Identifiable {
        let id: Int
        let radky: [(jmeno: String?, text: String)]
        let original: String?
    }

    @Published private(set) var repliky: [Replika] = []
    private var dalsi = 0

    /// Ukázaný překlad (a anglický originál) – volá Ps5Model po poslání do TV.
    func pridat(preklad: String, original: String?) {
        let radky = preklad.split(separator: "\n").map { Self.rozdelit(String($0)) }
        guard !radky.isEmpty else { return }
        // oprava téže repliky hned po sobě (DeepL / offline) přepíše poslední, ne nový řádek
        if let posledni = repliky.last, posledni.original != nil, posledni.original == original {
            repliky[repliky.count - 1] = Replika(id: posledni.id, radky: radky, original: original)
            return
        }
        dalsi += 1
        repliky.append(Replika(id: dalsi, radky: radky, original: original))
        if repliky.count > 300 { repliky.removeFirst(repliky.count - 300) }
    }

    /// „MAREK: text“ → jméno a text (jméno krátké, bez věty; jinak celý řádek jako text).
    private static func rozdelit(_ r: String) -> (jmeno: String?, text: String) {
        guard let i = r.range(of: ": "), r.distance(from: r.startIndex, to: i.lowerBound) <= 24 else { return (nil, r) }
        let jmeno = String(r[..<i.lowerBound])
        guard !jmeno.contains("."), !jmeno.isEmpty else { return (nil, r) }
        return (jmeno, String(r[i.upperBound...]))
    }
}

struct TitulkyKeCteni: View {
    @ObservedObject private var cteni = CteniTitulku.shared
    @State private var cerny = false
    private let zluta = Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)

    var body: some View {
        ScrollViewReader { posun in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    if cteni.repliky.isEmpty {
                        Text(Texty.t("rf_empty")).foregroundColor(.secondary).padding(.top, 40)
                    }
                    ForEach(cteni.repliky) { r in
                        VStack(alignment: .leading, spacing: 4) {
                            ForEach(Array(r.radky.enumerated()), id: \.offset) { _, radek in
                                (radek.jmeno.map { Text($0 + ": ").bold().foregroundColor(zluta) } ?? Text(""))
                                    + Text(radek.text).foregroundColor(.white)
                            }
                            .font(.system(size: 20))
                            if VzhledNastaveni.original, let o = r.original {
                                Text(o).font(.footnote).foregroundColor(Color(white: 0.55))
                            }
                        }
                        .id(r.id)
                    }
                }
                .padding(16)
            }
            .onChange(of: cteni.repliky.last?.id) { id in
                if let id { withAnimation { posun.scrollTo(id, anchor: .bottom) } }
            }
            .onAppear { if let id = cteni.repliky.last?.id { posun.scrollTo(id, anchor: .bottom) } }
        }
        .background(Color.black.ignoresSafeArea())
        .navigationTitle(Texty.t("rf_btn"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button { cerny = true } label: { Image(systemName: "moon.fill") }
                    .accessibilityLabel(Texty.t("bs_btn"))
            }
        }
        .fullScreenCover(isPresented: $cerny) { CernyDisplej { cerny = false } }
    }
}
