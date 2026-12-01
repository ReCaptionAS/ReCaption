// DeepL (díl 3, pokračování – viz ios/CTI-ME.md): lepší překlad přes internet vlastním klíčem hráče, stejná
// logika jako core/Deepl.kt na Androidu (adresa, tělo požadavku, čtení odpovědi) přes bridge v Jadro.kt – tady
// jen síťové volání ve Swiftu. Se slovníkem vybrané hry (jména v originále, rod postav – PrekladTitulku v Jadro.kt),
// bez klíče nebo při chybě DeepL offline překladač iPhonu (OfflinePreklad.swift).

import Foundation
import Security
import Jadro

enum DeeplClient {
    /// Přeloží titulek do jazyka [cilovyKod] (kód Lang, např. „cs“) se slovníkem hry [hra] ("" = univerzální profil)
    /// – postup v PrekladTitulku (Jadro.kt, jako DeeplTranslator / OfflineTranslator na Androidu). Napřed DeepL (je-li
    /// klíč a jazyk), bez něj nebo při jeho chybě offline překladač iPhonu (OfflinePreklad); co nepřeloží ani ten,
    /// zůstane anglicky. Dokončení vždy na hlavním vlákně a vždy s textem.
    /// [druh] = druh textu pro hotové překlady hry (ReadyKind: „t“ telefon, „i“ tip…; "" = replika / pokyn).
    static func preloz(_ text: String, do cilovyKod: String, hra: String, mluvci: String = "", druh: String = "", dokonceno: @escaping (String) -> Void) {
        let slovnik = UserDefaults.standard.string(forKey: "dict_" + cilovyKod) ?? ""
        GameList.hotoveHlidat(hra: hra, cil: cilovyKod)
        let ukol = PrekladTitulku(text: text, langCode: cilovyKod, hraId: hra, slovnik: slovnik, zdroj: JazykTitulku.kod, mluvci: mluvci, druh: druh)
        func offline() {
            let vstupy = ukol.offlineTexty()
            guard !vstupy.isEmpty else {
                let hotovo = ukol.hotovo(json: nil)
                DispatchQueue.main.async { dokonceno(hotovo) }; return
            }
            Task {
                let preklady = await OfflinePreklad.shared.preloz(vstupy)
                let hotovo = ukol.hotovoOffline(preklady: preklady)
                DispatchQueue.main.async { dokonceno(hotovo) }
            }
        }
        guard let klic = DeeplUlozeni.nactiKlic(), !klic.isEmpty,
              let cil = ReCaptionJadro.shared.deeplTarget(langCode: cilovyKod),
              let telo = ukol.telo(target: cil) else { offline(); return }
        var req = URLRequest(url: URL(string: ReCaptionJadro.shared.deeplTranslateUrl(key: klic))!)
        req.httpMethod = "POST"
        // Jako Deepl.WAIT_MS na Androidu nečekat dlouho – titulek by v TV přišel pozdě.
        req.timeoutInterval = 3
        req.setValue(ReCaptionJadro.shared.deeplAuthHeader(key: klic), forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = Data(telo.utf8)

        URLSession.shared.dataTask(with: req) { data, odpoved, chyba in
            var json: String?
            if chyba == nil, (odpoved as? HTTPURLResponse)?.statusCode == 200, let data {
                json = String(data: data, encoding: .utf8)
            }
            guard ukol.deeplPlatny(json: json) else { offline(); return }
            let hotovo = ukol.hotovo(json: json)
            DispatchQueue.main.async { dokonceno(hotovo) }
        }.resume()
    }
}

/// Klíč DeepL v Keychain – patří jen hráči, nikde jinde se neukládá (stejná zásada jako na Androidu).
extension DeeplClient {
    /// Totéž jako async (DeepL, jinak offline, jinak anglicky).
    static func preloz(_ text: String, do cilovyKod: String, hra: String, mluvci: String = "", druh: String = "") async -> String {
        await withCheckedContinuation { c in preloz(text, do: cilovyKod, hra: hra, mluvci: mluvci, druh: druh) { c.resume(returning: $0) } }
    }

    /// Víc textů souběžně (odstavce telefonu – jako Android od 1.00-rc21); [mluvci] = mluvčí pro rod u každého textu.
    /// Hotové překlady hry se hledají jako text telefonu („t“).
    static func prelozVse(_ texty: [String], do cilovyKod: String, hra: String, mluvci: @escaping (String) -> String) async -> [String] {
        await withTaskGroup(of: (Int, String).self) { g in
            for (i, t) in texty.enumerated() {
                let m = mluvci(t)
                g.addTask { (i, await preloz(t, do: cilovyKod, hra: hra, mluvci: m, druh: "t")) }
            }
            var out = texty
            for await (i, t) in g { out[i] = t }
            return out
        }
    }
}

enum DeeplUlozeni {
    private static let sluzba = "cz.recaption.deepl"
    private static let ucet = "klic"

    static func ulozKlic(_ klic: String) {
        let uklizeny = ReCaptionJadro.shared.deeplCleanKey(raw: klic)
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: sluzba, kSecAttrAccount as String: ucet]
        SecItemDelete(dotaz as CFDictionary)
        guard !uklizeny.isEmpty else { return }
        var pridat = dotaz
        pridat[kSecValueData as String] = Data(uklizeny.utf8)
        SecItemAdd(pridat as CFDictionary, nil)
    }

    static func nactiKlic() -> String? {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: sluzba, kSecAttrAccount as String: ucet,
                                     kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var vysledek: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess,
              let data = vysledek as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }
}
