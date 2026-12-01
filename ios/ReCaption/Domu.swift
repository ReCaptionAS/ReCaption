// Stránka Domů: stav v krátkých bodech s tečkou (zelená = jede, oranžová = čeká, šedá = informace),
// jako Domů na Androidu.

import SwiftUI
import Jadro

private let zluta = Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)
private let zelena = Color(red: 0.36, green: 0.80, blue: 0.45)
private let oranzova = Color(red: 0.98, green: 0.62, blue: 0.25)
private let seda = Color(white: 0.55)
private let pozadi = Color(red: 20 / 255, green: 23 / 255, blue: 29 / 255)
/// Barvy tlačítek přehrávače jako na Androidu (▶ zeleně, ■ růžovočerveně, co nejde, ztlumeně – MEDIA_OFF).
private let stopCervena = Color(red: 0.93, green: 0.35, blue: 0.45)
private let tlumene = Color(white: 0.22)

struct Domu: View {
    @ObservedObject var model: Model
    @ObservedObject private var ps5 = Ps5Model.shared
    @ObservedObject private var novaVerze = NovaVerze.shared
    /// Odpovědi vývojáře na hlášení – nepřečtená oranžově nahoře v přehledu, klepnutím okno s textem (jako Android).
    @ObservedObject private var odpovedi = OdpovediVyvojare.shared
    @State private var otevrenaOdpoved: OdpovedVyber?
    /// Černý displej (☾) – otevřený přes celou obrazovku, dokud se neklepne nebo neskončí spojení.
    @State private var cerny = false
    @ObservedObject private var snimky = ZaznamSnimku.shared
    @State private var snimkyDomu = ZaznamSnimku.naDomu
    /// Oranžově od 450 ms, zpět zeleně pod 350 ms (neblikne) – jako speedWarn na Androidu.
    @State private var rychlostVarovani = false
    /// Je uložený klíč DeepL? Čte se z Keychainu jen při zobrazení stránky, ne při každém překreslení.
    @State private var maDeepl = false
    /// Průvodce prvním spuštěním (Pruvodce.swift) – jen poprvé.
    @State private var pruvodce = PruvodceStav.ukazat

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 0) {
                    Text("Re").foregroundColor(.white)
                    Text("Caption").foregroundColor(zluta)
                }
                .font(.system(size: 34, weight: .bold))
                .padding(.top, 24)

                // Tlačítka nahoře nad přehledem jako na Androidu (▶ ■ přes celou šířku); nespárovaná PS5 = Spárovat.
                prehravac

                VStack(alignment: .leading, spacing: 12) {
                    ForEach(odpovedi.neprectene, id: \.kod) { o in
                        Button { otevrenaOdpoved = OdpovedVyber(odpoved: o) } label: {
                            HStack(spacing: 12) {
                                Circle().fill(oranzova).frame(width: 10, height: 10)
                                Text(Texty.t("dr_row") + " · " + o.zobrazeny).foregroundColor(.white)
                                Spacer()
                                Image(systemName: "chevron.right").foregroundColor(seda)
                            }
                        }
                    }
                    konzoleRadek
                    odmitnutiRadek
                    vypadkyRadek
                    tvRadek
                    // ReCaption v TV LG X · nová Y – Aktualizovat v TV (LgRezim.swift)
                    LgDomuRadky(televize: model.tv.televize)
                    jazykRadek
                    if let hra = vybranaHra {
                        Radek(barva: zelena, text: hra)
                    }
                    // odhad hry z titulků (jako Android v telefonu): malou větou, Přepnout / Nechat – nic se nepřepne samo
                    if let navrh = ps5.navrhHry {
                        VStack(alignment: .leading, spacing: 8) {
                            Radek(barva: oranzova, text: navrh.nazev + "?")
                            Text(Texty.t("gp_guess_desc").replacingOccurrences(of: "%s", with: navrh.nazev))
                                .font(.footnote).foregroundColor(seda).padding(.leading, 22)
                            HStack(spacing: 10) {
                                Button(Texty.t("gp_switch")) { ps5.prijmoutNavrh() }
                                    .padding(.horizontal, 14).padding(.vertical, 8)
                                    .background(zluta).foregroundColor(.black).cornerRadius(10)
                                Button(Texty.t("gp_keep")) { ps5.odmitnoutNavrh() }
                                    .padding(.horizontal, 14).padding(.vertical, 8)
                                    .background(Color(white: 0.2)).foregroundColor(.white).cornerRadius(10)
                            }
                            .padding(.leading, 22)
                        }
                    }
                    platnostRadek
                    // rychlost čtení úplně dole pod čarou, jen při spojení (jako Android od 0.97.71)
                    if ps5.spojeniStav == .pripojeno, ps5.rychlostCteni > 0 {
                        Divider().background(Color(white: 0.25))
                        Radek(barva: rychlostVarovani ? oranzova : zelena,
                              text: Texty.t("h_speed").replacingOccurrences(of: "%d", with: "\(ps5.rychlostCteni)") +
                                (ps5.velikostObrazu.isEmpty ? "" : " · " + ps5.velikostObrazu))
                            .onChange(of: ps5.rychlostCteni) { ms in
                                rychlostVarovani = ms >= 450 || (rychlostVarovani && ms >= 350)
                            }
                    }
                    // novější sestavení ke stažení – aktualizovat jde jen novým nahráním (odkaz na návod)
                    if let nova = novaVerze.nova {
                        Link(destination: NovaVerze.navod) {
                            HStack(spacing: 12) {
                                Circle().fill(oranzova).frame(width: 10, height: 10)
                                Text(Texty.t("upd_nova", nova)).foregroundColor(.white)
                                Spacer()
                                Image(systemName: "chevron.right").foregroundColor(seda)
                            }
                        }
                    }
                    if model.tv.chyba != nil && !model.tv.nasloucha {
                        Radek(barva: oranzova, text: Texty.t("port"))
                    }
                    if let a = model.adresa {
                        Radek(barva: seda, text: Texty.t("phone", a))
                    } else {
                        Radek(barva: oranzova, text: Texty.t("wifi_off"))
                    }
                }

                Button(action: model.zkusebniVeta) {
                    Text(Texty.t("test"))
                        .font(.headline)
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .background(model.tv.pripojeno > 0 ? zluta : Color(white: 0.25))
                        .foregroundColor(model.tv.pripojeno > 0 ? .black : Color(white: 0.6))
                        .cornerRadius(12)
                }
                .disabled(model.tv.pripojeno == 0)
                .accessibilityIdentifier("zkouska")

                // Snímky ze hry (jako snapHomeRow na Androidu) – jen s volbou v Nastavení
                if snimkyDomu {
                    HStack(spacing: 10) {
                        Radek(barva: snimky.nahrava ? zelena : seda,
                              text: snimky.nahrava ? Texty.t("sn_nahrava", "\(snimky.pocet)") : Texty.t("sn_radek"))
                        Spacer()
                        Button { snimky.prepnout() } label: {
                            Image(systemName: snimky.nahrava ? "stop.fill" : "record.circle").font(.title3)
                                .frame(width: 64, height: 44)
                                .background(snimky.nahrava ? stopCervena : (ps5.spojeniStav == .pripojeno ? zelena : tlumene))
                                .foregroundColor(.black).cornerRadius(10)
                        }
                        .disabled(!snimky.nahrava && ps5.spojeniStav != .pripojeno)
                        .accessibilityIdentifier("snimky")
                    }
                }

                // Titulky ke čtení (jako Android v telefonu, vždy – i po zastavení dočíst)
                MenuRadek(nazev: "≡ " + Texty.t("rf_btn"), destination: TitulkyKeCteni())

                // Pořadí jako na Androidu: Titulky před Konzolí (přání majitele 20. 11. 2026 – CLAUDE.md).
                MenuRadek(nazev: ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "m_look"), destination: TitulkyScreen())
                MenuRadek(nazev: Texty.t("ps5_nadpis"), destination: Ps5Screen(appModel: model))
                MenuRadek(nazev: ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "m_help"), destination: NapovedaScreen())
                // Poslat vývojáři i z Domů (dočasně, od 1.4-rc22 – testeři iPhonu; opakované odesílání brzdí ReportThrottle)
                MenuRadek(nazev: Texty.t("hl_sekce"), destination: Form { HlaseniSekce(appModel: model) }
                    .navigationTitle(Texty.t("hl_sekce")))

                // Podpořit ReCaption ☕ – šedý řádek dole jako na Androidu (stránka v Safari)
                if !Obchod.zObchodu, let url = Podpora.adresa {
                    Link(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "sup_row"), destination: url)
                        .font(.subheadline)
                        .foregroundColor(seda)
                }

                Text(Texty.t("ver", model.verze))
                    .font(.footnote)
                    .foregroundColor(seda)
                    .padding(.top, 8)
            }
            .padding(.horizontal, 20)
        }
        .background(pozadi.ignoresSafeArea())
        .onAppear { maDeepl = !(DeeplUlozeni.nactiKlic() ?? "").isEmpty; snimkyDomu = ZaznamSnimku.naDomu }
        .fullScreenCover(isPresented: $cerny) { CernyDisplej { cerny = false } }
        .sheet(item: $otevrenaOdpoved) { v in OdpovedView(odpoved: v.odpoved, appModel: model) { otevrenaOdpoved = nil } }
        // po konci spojení se černý displej zavře sám (jako Android po zastavení překladu)
        .onChange(of: ps5.spojeniStav == .pripojeno) { pripojeno in if !pripojeno { cerny = false } }
        .fullScreenCover(isPresented: $pruvodce) {
            Pruvodce(model: model) {
                UserDefaults.standard.set(true, forKey: PruvodceStav.klic)
                pruvodce = false
                maDeepl = !(DeeplUlozeni.nactiKlic() ?? "").isEmpty
            }
        }
        // Ozubené kolo je vidět pořád, mimo řadu menu – stejně jako na Androidu (v telefonu vpravo nahoře).
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                NavigationLink(destination: NastaveniScreen(appModel: model)) {
                    Image(systemName: "gearshape").foregroundColor(.white)
                }
            }
        }
    }

    @ViewBuilder private var prehravac: some View {
        if !ps5.konzolePripravena {
            NavigationLink(destination: Ps5Screen(appModel: model)) {
                Text(Texty.t(Konzole.jeXbox ? "xbi_btn" : "home_parovat"))
                    .font(.headline)
                    .frame(maxWidth: .infinity, minHeight: 56)
                    .background(zluta).foregroundColor(.black).cornerRadius(12)
            }
        } else {
            let bezi = ps5.spojeniStav != nil
            let pauza = ps5.pozastaveno
            HStack(spacing: 10) {
                // ▶ spojí, po ❚❚ pokračuje (jako Android: ▶ zeleně, ❚❚ žlutě, co nejde, ztlumeně)
                Button { if pauza { ps5.pozastavit(false) } else { ps5.pripojit() } } label: {
                    Image(systemName: "play.fill").font(.title2)
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .background(bezi && !pauza ? tlumene : zelena).foregroundColor(bezi && !pauza ? seda : .black).cornerRadius(12)
                }
                .disabled(bezi && !pauza)
                .accessibilityLabel(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: pauza ? "b_resume" : "b_start"))
                .accessibilityIdentifier("start")
                Button { ps5.pozastavit(true) } label: {
                    Image(systemName: "pause.fill").font(.title2)
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .background(bezi && !pauza ? zluta : tlumene).foregroundColor(bezi && !pauza ? .black : seda).cornerRadius(12)
                }
                .disabled(!bezi || pauza)
                .accessibilityLabel(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "b_pause"))
                .accessibilityIdentifier("pause")
                Button { ps5.odpojit() } label: {
                    Image(systemName: "stop.fill").font(.title2)
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .background(bezi ? stopCervena : tlumene).foregroundColor(bezi ? .black : seda).cornerRadius(12)
                }
                .disabled(!bezi)
                .accessibilityIdentifier("stop")
                // ☾ černý displej – jen při spojení (jako tlačítko black na Androidu v telefonu)
                if ps5.spojeniStav == .pripojeno {
                    Button { cerny = true } label: {
                        Image(systemName: "moon.fill").font(.title2)
                            .frame(maxWidth: .infinity, minHeight: 56)
                            .background(Color(white: 0.2)).foregroundColor(.white).cornerRadius(12)
                    }
                    .accessibilityLabel(Texty.t("bs_btn"))
                    .accessibilityIdentifier("black")
                }
            }
        }
    }

    /// Obraz z konzole opakovaně vypadává (jako řádek „… · výpadky obrazu“ na Androidu) s radou ze společné Nápovědy.
    @ViewBuilder private var vypadkyRadek: some View {
        if ps5.vypadkyObrazuVarovani {
            let t = { (k: String) in ReCaptionJadro.shared.text(lang: Texty.jazyk, key: k) }
            Radek(barva: oranzova, text: t(Konzole.jeXbox ? "nt_img_xbox" : "nt_img_ps") + " · " + t("nt_drops"))
            Text(t("hc7_net")).font(.footnote).foregroundColor(seda).padding(.leading, 22)
        }
    }

    /// Proč PS5 spojení odmítla (ps5_ref_… ze společných textů jako na Androidu; IN_USE = ls_other_device).
    @ViewBuilder private var odmitnutiRadek: some View {
        if !ps5.odmitnuti.isEmpty, ps5.spojeniStav != .pripojeno {
            let klic = ps5.odmitnuti == "IN_USE" ? "ls_other_device" : "ps5_ref_" + ps5.odmitnuti.lowercased()
            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: klic))
                .font(.footnote).foregroundColor(oranzova).padding(.leading, 22)
        }
    }

    /// Konzole jako na Androidu: jméno a jedno slovo stavu; čekání se slabým běžícím pruhem.
    @ViewBuilder private var konzoleRadek: some View {
        if let jmeno = ps5.jmenoKonzole {
            switch ps5.spojeniStav {
            case .pripojeno where ps5.pozastaveno:
                Radek(barva: oranzova, text: jmeno + " · " + ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "st_paused").lowercased())
            case .pripojeno:
                Radek(barva: zelena, text: Texty.t("home_ps5_on", jmeno))
            case .pripojovani, .znovu, .zadostOKod:
                VStack(alignment: .leading, spacing: 6) {
                    Radek(barva: oranzova, text: Texty.t("home_ps5_wait", jmeno))
                    ProgressView().progressViewStyle(.linear).tint(oranzova.opacity(0.5)).padding(.leading, 22)
                }
            case .spi:
                VStack(alignment: .leading, spacing: 6) {
                    Radek(barva: oranzova, text: Texty.t(Konzole.jeXbox ? "xbi_off" : "home_ps5_sleep", jmeno))
                    ProgressView().progressViewStyle(.linear).tint(oranzova.opacity(0.5)).padding(.leading, 22)
                }
            case .konec:
                Radek(barva: oranzova, text: Texty.t("home_ps5_off", jmeno))
            case nil:
                Radek(barva: seda, text: Texty.t("home_ps5_paired", jmeno))
            }
        } else {
            Radek(barva: oranzova, text: Texty.t(Konzole.jeXbox ? "xbi_none" : "home_ps5_none"))
        }
    }

    /// Jazyk překladu a režim (DeepL / offline); bez běžícího spojení šedě jako na Androidu.
    private var jazykRadek: some View {
        let kod = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
        let nazev = ReCaptionJadro.shared.targetLanguages()
            .map { $0.split(separator: "|", maxSplits: 1).map(String.init) }
            .first { $0.first == kod }.flatMap { $0.count > 1 ? $0[1] : nil } ?? kod
        let deepl = maDeepl && ReCaptionJadro.shared.deeplTarget(langCode: kod) != nil
        return Radek(barva: ps5.spojeniStav == .pripojeno ? zelena : seda,
                     text: Texty.t(deepl ? "home_jazyk_deepl" : "home_jazyk_off", nazev))
    }

    /// Do kdy poběží aplikace nahraná zdarma (Platnost.swift): šedě, poslední 2 dny oranžově, po konci červeně.
    @ViewBuilder private var platnostRadek: some View {
        if let dni = Platnost.zbyvaDni(), let datum = Platnost.datum() {
            if dni < 0 {
                Radek(barva: .red, text: Texty.t("plat_konec"))
            } else {
                Radek(barva: dni <= 2 ? oranzova : seda, text: Texty.t("plat_do", datum, dni))
            }
        }
    }

    /// Vybraná hra (Titulky → Hra); univerzální profil = řádek není (jako na Androidu).
    private var vybranaHra: String? {
        let id = UserDefaults.standard.string(forKey: "hra_id") ?? ""
        guard !id.isEmpty else { return nil }
        return GameList.hry.first { $0.id == id }?.nazev
    }

    @ViewBuilder private var tvRadek: some View {
        let tv = model.tv
        if tv.pripojeno > 1 {
            Radek(barva: zelena, text: "\(tv.pripojeno) TV · " + Texty.t("tv_st_on"))
        } else if tv.pripojeno == 1 {
            Radek(barva: zelena, text: (tv.televize.first?.nazev ?? "TV") + " · " + Texty.t("tv_st_on"))
        } else if TypTv.ulozeny == .androidCte {
            // celá ReCaption TV čte sama – iPhone jen pomáhá s nastavením (TypTv.swift)
            Radek(barva: seda, text: "Android TV · " + Texty.t("atv_cte_domu"))
        } else {
            VStack(alignment: .leading, spacing: 6) {
                Radek(barva: oranzova, text: (TypTv.ulozeny?.kratky ?? "TV") + " · " + Texty.t("tv_st_off"))
                // slabý běžící pruh: čeká se, až se TV připojí sama (ui.waiting() na Androidu)
                ProgressView().progressViewStyle(.linear).tint(oranzova.opacity(0.5))
                    .padding(.leading, 22)
            }
        }
    }
}

private struct Radek: View {
    let barva: Color
    let text: String

    var body: some View {
        HStack(spacing: 12) {
            Circle().fill(barva).frame(width: 10, height: 10)
            Text(text).foregroundColor(.white).font(.body)
        }
    }
}

/// Řádek menu na Domů (jako „Titulky“/„Konzole“ na Androidu) – odkaz na vlastní stránku s „›“ vpravo.
private struct MenuRadek<Destination: View>: View {
    let nazev: String
    let destination: Destination

    var body: some View {
        NavigationLink(destination: destination) {
            HStack {
                Text(nazev)
                Spacer()
                Image(systemName: "chevron.right").foregroundColor(seda)
            }
            .foregroundColor(.white)
            .padding(.vertical, 14).padding(.horizontal, 16)
            .background(Color(white: 0.16))
            .cornerRadius(12)
        }
    }
}
