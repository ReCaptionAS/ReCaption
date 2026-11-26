// Přihlášení účtem PlayStation na iPhonu – dvě cesty (připomínka testera 26. 11. 2026, schváleno majitelem):
//  1. hlavní „Přihlásit v aplikaci“: okno se stránkou Sony uvnitř aplikace (PrihlaseniView v Ps5Auth.swift), kód z adresy
//     „redirect“ si aplikace vezme sama; v okně je vidět adresa stránky a tlačítko „Otevřít v prohlížeči“,
//  2. záložní „Přihlásit ve výchozím prohlížeči“ (Safari, Chrome… s uloženými hesly): po přihlášení se adresa bílé stránky
//     „redirect“ zkopíruje a vloží sem (systémové Vložit bez dotazu na schránku). Kód z adresy bere společný kód s Androidem
//     (Ps5.authCodeFromTyped přes Jadro). ASWebAuthenticationSession kód sám nevezme – Sony přesměruje na svou https adresu,
//     kterou si aplikace nemůže nárokovat.
// Používá se v Konzoli (párování) i v pomocníkovi přihlášení pro Android TV (PomocnikPrihlaseni.swift).

import SwiftUI
import UIKit
import Jadro

private let zluta = Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)
private let cervena = Color(red: 0.94, green: 0.33, blue: 0.33)
private let seda = Color(white: 0.55)

struct PrihlaseniSonyVolby: View {
    /// true = velká tlačítka (pomocník), false = řádky ve formuláři (Konzole)
    let velka: Bool
    let naKod: (String) -> Void

    @State private var vAplikaci = false
    @State private var prohlizec = false
    @State private var adresa = ""
    @State private var spatna = false

    var body: some View {
        // sheet jen u prvního tlačítka – modifikátor na Group by se přidal ke každému řádku formuláře
        tlacitko(Texty.t("ps_v_aplikaci"), hlavni: true) { vAplikaci = true }
            .sheet(isPresented: $vAplikaci) {
                PrihlaseniWeb(naKod: naKod, naProhlizec: {
                    vAplikaci = false
                    otevriProhlizec()
                })
            }
        tlacitko(Texty.t("ps_v_prohlizeci"), hlavni: false) { otevriProhlizec() }
        if prohlizec { vlozeni }
    }

    /// Políčko pro adresu „redirect“ z výchozího prohlížeče.
    @ViewBuilder private var vlozeni: some View {
        Text(Texty.t("ps_druhy")).font(.footnote).foregroundColor(zluta)
        Text(Texty.t("ps_vlozit_jak")).font(.footnote).foregroundColor(seda)
        HStack {
            TextField("https://…/redirect?code=…", text: $adresa)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .keyboardType(.URL)
                .onSubmit { zkus() }
            PasteButton(payloadType: String.self) { texty in
                Task { @MainActor in
                    adresa = texty.first ?? ""
                    zkus()
                }
            }
            .labelStyle(.titleOnly)
            .tint(zluta)
        }
        .padding(velka ? 10 : 0)
        .background(velka ? Color(white: 0.16) : Color.clear)
        .cornerRadius(10)
        tlacitko(Texty.t("ps_odeslat"), hlavni: false) { zkus() }
        if spatna { Text(Texty.t("ps_spatna")).font(.footnote).foregroundColor(cervena) }
    }

    private func otevriProhlizec() {
        adresa = ""
        spatna = false
        prohlizec = true
        Zaznam.pis("PSN|přihlášení ve výchozím prohlížeči")
        UIApplication.shared.open(Ps5Auth.prihlasovaciUrl)
    }

    private func zkus() {
        guard let kod = ReCaptionJadro.shared.ps5AuthCode(textNeboUrl: adresa) else {
            spatna = !adresa.trimmingCharacters(in: .whitespaces).isEmpty
            return
        }
        spatna = false
        prohlizec = false
        adresa = ""
        naKod(kod)
    }

    @ViewBuilder private func tlacitko(_ text: String, hlavni: Bool, akce: @escaping () -> Void) -> some View {
        if velka {
            Button(action: akce) {
                Text(text).font(.headline).frame(maxWidth: .infinity, minHeight: 52)
                    .background(hlavni ? zluta : Color(white: 0.2))
                    .foregroundColor(hlavni ? .black : .white).cornerRadius(12)
            }
        } else {
            Button(text, action: akce)
        }
    }
}

/// Okno přihlášení v aplikaci (PrihlaseniView) pro SwiftUI.
private struct PrihlaseniWeb: UIViewControllerRepresentable {
    let naKod: (String) -> Void
    let naProhlizec: () -> Void

    func makeUIViewController(context: Context) -> PrihlaseniView {
        let vc = PrihlaseniView()
        vc.naKod = naKod
        vc.naProhlizec = naProhlizec
        return vc
    }

    func updateUIViewController(_ uiViewController: PrihlaseniView, context: Context) {}
}
