// Offline překlad (díl 3, pokračování): překladač Applu (framework Translation, iOS 18+) místo Google ML Kit
// Translate na Androidu – bez internetu a bez knihovny navíc. Postup kolem něj (pevné překlady, jména za
// značkami, tykání, rod postav) je společný s Androidem v PrekladTitulku (Jadro.kt) – tady jen samotný překlad.
//
// Relaci překladače dává jen SwiftUI (.translationTask na kořenovém pohledu, OfflinePrekladUkol níž); jen taková
// smí požádat o stažení jazyka. Relace se nesmí odnést mimo svou úlohu, proto si požadavky bere z fronty
// (AsyncStream) přímo v ní. Každý požadavek má pojistku 3 s: když relace neběží, jazyk se stahuje nebo iPhone
// jazyk neumí, titulek nečeká a jde do TV anglicky (stejně jako dřív bez DeepL).
// Které jazyky iPhone offline umí, záleží na verzi iOS – zjistí se až v telefonu (stav()).

import Foundation
import SwiftUI
#if canImport(Translation)
import Translation
#endif
import Jadro

/// Jeden požadavek na překlad: výsledek se předá jen jednou (překlad, nebo pojistka po 3 s – co přijde dřív).
final class OfflinePozadavek: @unchecked Sendable {
    let texty: [String]
    /// Jen požádat o stažení jazyka (tlačítko v Titulkách), nic nepřekládat.
    let pripravit: Bool
    private let zamek = NSLock()
    private var vysledek: [String]?
    private var cekatel: (([String]) -> Void)?

    init(texty: [String], pripravit: Bool = false) { self.texty = texty; self.pripravit = pripravit }

    func vyridit(_ v: [String]) {
        zamek.lock()
        guard vysledek == nil else { zamek.unlock(); return }
        vysledek = v
        let c = cekatel
        cekatel = nil
        zamek.unlock()
        c?(v)
    }

    func cekej(_ c: @escaping ([String]) -> Void) {
        zamek.lock()
        if let v = vysledek { zamek.unlock(); c(v); return }
        cekatel = c
        zamek.unlock()
    }
}

actor OfflinePreklad {
    static let shared = OfflinePreklad()
    static let pojistka: TimeInterval = 3

    private var fronta: AsyncStream<OfflinePozadavek>.Continuation?
    /// Požadavky, než se relace rozběhne (nejvýš pár – starší dostanou hned prázdný výsledek).
    private var cekajici: [OfflinePozadavek] = []

    /// Paměť překladů (jako `cache` v TranslatorService na Androidu, PametPrekladu v Jadru): stejný text se podruhé
    /// nepřekládá – je hned a vždy stejně a nečeká ve frontě (dřív ho pojistka 3 s při plné frontě pustila anglicky).
    /// Jedna paměť na dvojici jazyků, uložená v Documents `preklady_<zdroj>-<cíl>.tsv`.
    private var pamet: PametPrekladu?
    private var pametPar = ""

    /// Dvojice jazyků, do které relace teď překládá (stejně jako OfflinePrekladUkol).
    private static func parTed() -> String {
        let d = UserDefaults.standard
        let j = d.string(forKey: "jazyk_prekladu") ?? ""
        let cil = j.isEmpty ? Texty.vychoziPreklad : j
        let z = ReCaptionJadro.shared.zdrojEfektivni(zdrojKod: d.string(forKey: "jazyk_zdroje") ?? "en", cilKod: cil)
        return z + "-" + ReCaptionJadro.shared.offlineJazyk(langCode: cil)
    }

    private static func soubor(_ par: String) -> URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("preklady_\(par).tsv")
    }

    private func pametPro(_ par: String) -> PametPrekladu {
        if let p = pamet, pametPar == par { return p }
        if let p = pamet, p.zmen() > 0 { ulozit(p, pametPar) }
        let p = PametPrekladu()
        if let text = try? String(contentsOf: Self.soubor(par), encoding: .utf8) { p.nacti(data: text) }
        pamet = p
        pametPar = par
        Zaznam.pis("PREKLAD|paměť \(par) \(p.pocet())")
        return p
    }

    /// Uloží novou část paměti hned (odchod aplikace na pozadí).
    func ulozitPamet() {
        if let p = pamet, p.zmen() > 0 { ulozit(p, pametPar) }
    }

    private func ulozit(_ p: PametPrekladu, _ par: String) {
        try? p.vypis().write(to: Self.soubor(par), atomically: true, encoding: .utf8)
    }

    /// Přeloží [texty] (angličtina → jazyk relace = jazyk překladu z Titulků); nepřeložený text = "".
    /// Napřed paměť překladů, překladač Applu jen pro texty, které v ní nejsou.
    func preloz(_ texty: [String]) async -> [String] {
        guard !texty.isEmpty else { return [] }
        let par = Self.parTed()
        let p = pametPro(par)
        var out = texty.map { p.najdi(text: $0) ?? "" }
        let chybi = texty.indices.filter { out[$0].isEmpty && !texty[$0].trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        guard !chybi.isEmpty else { return out }
        let nove = await prelozPrekladacem(chybi.map { texty[$0] })
        // jazyk se mezitím změnil → do paměti nového jazyka nepatří překlad do starého (jako Android)
        let platne = Self.parTed() == par
        for (j, i) in chybi.enumerated() where j < nove.count {
            out[i] = nove[j]
            if platne, !nove[j].isEmpty { p.uloz(text: texty[i], preklad: nove[j]) }
        }
        if p.zmen() >= 10, pametPar == par { ulozit(p, par) }
        return out
    }

    /// Jen překladač Applu (bez paměti); po pojistce 3 s prázdné.
    private func prelozPrekladacem(_ texty: [String]) async -> [String] {
        let prazdne = Array(repeating: "", count: texty.count)
        let p = OfflinePozadavek(texty: texty)
        zaradit(p)
        DispatchQueue.global().asyncAfter(deadline: .now() + Self.pojistka) { p.vyridit(prazdne) }
        return await withCheckedContinuation { c in p.cekej { c.resume(returning: $0) } }
    }

    /// Požádá o stažení jazyka překladu (iOS ukáže vlastní dotaz). Bez pojistky – čeká se na hráče.
    func pripravit() {
        zaradit(OfflinePozadavek(texty: [], pripravit: true))
    }

    private func zaradit(_ p: OfflinePozadavek) {
        if let f = fronta, case .enqueued(_) = f.yield(p) { return }
        cekajici.append(p)
        if cekajici.count > 4 { cekajici.removeFirst().vyridit([]) }
    }

    /// Nová fronta pro právě rozběhnutou relaci (stará skončila se zrušením své úlohy – např. jiný jazyk).
    private func novaFronta() -> AsyncStream<OfflinePozadavek> {
        var pokracovani: AsyncStream<OfflinePozadavek>.Continuation?
        let s = AsyncStream<OfflinePozadavek> { pokracovani = $0 }
        fronta?.finish()
        fronta = pokracovani
        for p in cekajici { pokracovani?.yield(p) }
        cekajici = []
        return s
    }

    #if canImport(Translation)
    /// Běží po celou dobu relace z .translationTask a vyřizuje požadavky jeden po druhém.
    @available(iOS 18.0, *)
    nonisolated func obsluhuj(_ session: TranslationSession) async {
        let s = await novaFronta()
        for await p in s {
            if p.pripravit {
                try? await session.prepareTranslation()
                p.vyridit([])
                continue
            }
            var out: [String] = []
            for t in p.texty {
                out.append((try? await session.translate(t))?.targetText ?? "")
            }
            p.vyridit(out)
        }
    }
    #endif

    enum Stav { case pripraveno, kestazeni, neumi, staryIos }

    /// Umí iPhone offline překládat do jazyka [kod] (kód jazyka překladu)? Jen ke zobrazení v Titulkách.
    static func stav(kod: String) async -> Stav {
        #if canImport(Translation)
        guard #available(iOS 18.0, *) else { return .staryIos }
        let cil = Locale.Language(identifier: ReCaptionJadro.shared.offlineJazyk(langCode: kod))
        switch await LanguageAvailability().status(from: Locale.Language(identifier: JazykTitulku.kod), to: cil) {
        case .installed: return .pripraveno
        case .supported: return .kestazeni
        default: return .neumi
        }
        #else
        return .staryIos
        #endif
    }
}

/// Na kořenový pohled aplikace: relace překladače pro jazyk překladu z Titulků (klíč „jazyk_prekladu“).
struct OfflinePrekladUkol: ViewModifier {
    @AppStorage("jazyk_prekladu") private var jazyk = ""
    @AppStorage("jazyk_zdroje") private var zdroj = "en"

    func body(content: Content) -> some View {
        #if canImport(Translation)
        if #available(iOS 18.0, *) {
            let kod = ReCaptionJadro.shared.offlineJazyk(langCode: jazyk.isEmpty ? Texty.vychoziPreklad : jazyk)
            let z = ReCaptionJadro.shared.zdrojEfektivni(zdrojKod: zdroj, cilKod: jazyk.isEmpty ? Texty.vychoziPreklad : jazyk)
            content.translationTask(TranslationSession.Configuration(
                source: Locale.Language(identifier: z), target: Locale.Language(identifier: kod))) { session in
                await OfflinePreklad.shared.obsluhuj(session)
            }
        } else {
            content
        }
        #else
        content
        #endif
    }
}
