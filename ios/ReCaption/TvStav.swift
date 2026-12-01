// Stav v TV (jako TvStatus.rows + statusMessage na Androidu): aplikace v TV LG / Samsung ukazuje vlevo nahoře řádky
// z iPhonu – „Telefon · překlad běží / neběží“, PS5, jazyk + DeepL / offline, vybraná hra. Model je posílá každé 2 s,
// jen při změně (a znovu, když se připojí další TV). Texty jsou společné s Androidem (tvs_…, h_con_…), v jazyce aplikace.

import Foundation
import Jadro

@MainActor
enum TvStav {
    private static func t(_ klic: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: klic) }

    static func zprava() -> String {
        let ps5 = Ps5Model.shared
        var barvy: [String] = []
        var texty: [String] = []
        func radek(_ b: String, _ text: String) { barvy.append(b); texty.append(text) }

        let jmeno = ps5.host.map { $0.nazev.isEmpty ? "PS5" : $0.nazev } ?? "PS5"
        let bezi = ps5.spojeniStav != nil
        radek(bezi ? "ok" : "pozor", t("tvs_dev_phone") + " · " + t(bezi ? "tvs_run" : "tvs_off"))
        if bezi, ps5.pomaleCteni { radek("pozor", t("tvs_dev_phone") + " · " + t("tvs_slow")) }
        // obraz opakovaně vypadává (jako TvStatus.rows na Androidu; pásmo Wi-Fi iPhone nezjistí, proto bez příčiny)
        if bezi, ps5.vypadkyObrazuVarovani { radek("pozor", t(Konzole.jeXbox ? "nt_img_xbox" : "nt_img_ps") + " · " + t("nt_drops")) }
        if ps5.host == nil {
            radek("pozor", jmeno + " · " + t("sum_nopair"))
        } else {
            switch ps5.spojeniStav {
            case .pripojeno:
                radek(ps5.dekodovanychSnimku > 0 ? "ok" : "pozor", jmeno + " · " + t(ps5.dekodovanychSnimku > 0 ? "tv_st_on" : "h_con_noimg"))
            case .spi:
                radek("pozor", jmeno + " · " + t("h_con_sleep"))
            case .pripojovani, .znovu, .zadostOKod:
                radek("info", jmeno + " · " + t("h_con_wait"))
            case .konec:
                radek("pozor", jmeno + " · " + t("h_con_fail"))
            case nil:
                radek("pozor", jmeno + " · " + t("h_con_ready"))
            }
        }
        // jazyk a hra: bez běžícího překladu jen informace (šedě), jako na Androidu
        let ok = bezi ? "ok" : "info"
        let kod = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
        let nazev = ReCaptionJadro.shared.targetLanguages()
            .map { $0.split(separator: "|", maxSplits: 1).map(String.init) }
            .first { $0.first == kod }.flatMap { $0.count > 1 ? $0[1] : nil } ?? kod
        let deepl = !(DeeplUlozeni.nactiKlic() ?? "").isEmpty && ReCaptionJadro.shared.deeplTarget(langCode: kod) != nil
        radek(ok, nazev + " · " + t(deepl ? "dl_mode_on" : "h_offline"))
        let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
        if !hra.isEmpty, let n = GameList.hry.first(where: { $0.id == hra })?.nazev { radek(ok, n) }
        return ReCaptionJadro.shared.stavZprava(barvy: barvy, texty: texty)
    }
}
