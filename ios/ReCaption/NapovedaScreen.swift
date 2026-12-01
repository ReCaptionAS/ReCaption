// Stránka Nápověda: kapitoly jako Nápověda na Androidu (help(), rozbalovací řádky), jen s texty pro iPhone – postup se
// od Androidu liší (Sideloadly, adresa PS5 ručně, offline překladač Applu). Pod kapitolami odkazy na web (pomoc/*.md).

import SwiftUI
import Jadro

struct NapovedaScreen: View {
    private struct Odkaz: Identifiable {
        let id = UUID()
        let klic: String
        let url: URL
    }

    /// Kapitoly: klíče textů nap_<n>_t (název) a nap_<n> (obsah) v Texty.swift.
    private let kapitoly = Array(1...7)

    private let odkazy: [Odkaz] = [
        Odkaz(klic: "nap_o_navod", url: URL(string: "https://recaption.pages.dev/pruvodce.html#tv=lg&na=iphone&k=0")!),
        Odkaz(klic: "nap_o_ucet", url: URL(string: "https://recaption.pages.dev/ps5.html#ucet")!),
        Odkaz(klic: "nap_o_deepl", url: URL(string: "https://recaption.pages.dev/deepl.html")!),
        Odkaz(klic: "nap_o_zacit", url: URL(string: "https://recaption.pages.dev/zacit.html")!),
    ].filter { !(Obchod.zObchodu && $0.klic == "nap_o_navod") }   // návod na Sideloadly v sestavení z obchodu není

    var body: some View {
        Form {
            Section {
                ForEach(kapitoly, id: \.self) { n in
                    DisclosureGroup("\(n). " + Texty.t("nap_\(n)_t")) {
                        // kapitola 7 (další volby) navíc s popisem anonymního počítání ze společných textů (anon_desc)
                        Text(Texty.t("nap_\(n)") + (n == 7 ? "\n\n" + ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "anon_desc") : ""))
                            .font(.callout)
                            .foregroundColor(.secondary)
                            .padding(.vertical, 4)
                    }
                    .tint(Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255))
                }
            }
            Section {
                ForEach(odkazy) { o in
                    Link(destination: o.url) {
                        HStack {
                            Text(Texty.t(o.klic)).foregroundColor(.primary)
                            Spacer()
                            Image(systemName: "arrow.up.right")
                        }
                    }
                }
            }
            Section {
                Text(Texty.t("napoveda_popis"))
                    .font(.footnote)
                    .foregroundColor(.secondary)
            }
        }
        .navigationTitle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "m_help"))
    }
}
