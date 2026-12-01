// Spojení s PS5: vlastní spojení bez knihovny chiaki-ng (RpSpojeni.swift – protokol dělá společné jádro core/rp,
// stejný postup jako vlastní spojení na Androidu, RpSession). Snímky se rovnou dekódují (H264Decoder, VideoToolbox)
// a čtou (TitulkyCteni).

import Foundation
import CoreGraphics
import CoreVideo
import Jadro

/// Stav spojení, jak ho chce ukázat Ps5Screen – jedna hodnota pro celý průběh, jako LinkStatus na Androidu.
enum Ps5SpojeniStav: Equatable {
    case pripojovani
    case pripojeno
    case zadostOKod(spatnyKod: Bool)
    case konec(duvod: String)
    /// PS5 v klidovém režimu – nebudí se, čeká se na zapnutí ovladačem (Ps5Model, Ps5Sonda).
    case spi
    /// Spojení skončilo a za chvíli se zkusí znovu (Ps5Opakovani – stejná pravidla jako Android).
    case znovu(duvod: String)
}

/// Jedno spojení s PS5. Vytvoří se nové pro každý pokus (jako Ps5Link.connect na Androidu) – po [konec] se
/// instance zahodí, opakování zajišťuje volající.
final class Ps5Connection {
    private var spojeni: RpSpojeniPs5?
    private var kontext: Kontext?
    private(set) var snimku: Int = 0
    private(set) var poslednichBajtu: Int = 0
    private(set) var dekodovanychSnimku: Int = 0
    private(set) var poslednaVelikost: CGSize = .zero

    /// Titulek k ukázání ("" = schovat) – jen při skutečné změně (Titulkovac/core.SubtitleTracker).
    var onTitulek: ((String) -> Void)?
    /// Úkol pod titulky ("" = schovat) – jen hry s pokyny v profilu (TitulkyCteni, UkolHry).
    var onUkol: ((String, SlozenyTitulek, UkolHry) -> Void)?
    /// Tip hry vlevo nahoře ("" = schovat) – jen hry s rohem ovládání v profilu (TitulkyCteni, TipyHry).
    var onTip: ((String, TipyHry) -> Void)? {
        didSet { titulky.onTip = onTip }
    }
    /// Menu hry (1 = nové / změněné, 2 = zavřené) – TitulkyCteni, MenuHry.
    var onMenu: ((Int, MenuHry) -> Void)? {
        didSet { titulky.onMenu = onMenu }
    }
    /// Telefon ve hře (1 = nový obsah, 2 = pryč) – TitulkyCteni, TelefonHry.
    var onTelefon: ((Int, TelefonHry) -> Void)? {
        didSet { titulky.onTelefon = onTelefon }
    }
    /// Upozornění vpravo dole (1 = nové, 2 = pryč) – TitulkyCteni, UpozorneniHry.
    var onUpozorneni: ((Int, UpozorneniHry) -> Void)? {
        didSet { titulky.onUpozorneni = onUpozorneni }
    }
    /// Menu vpravo dole (1 = nové / změněné, 2 = pryč) – TitulkyCteni, RohHry.
    var onRoh: ((Int, RohHry) -> Void)? {
        didSet { titulky.onRoh = onRoh }
    }

    private let onZmena: (Ps5SpojeniStav) -> Void
    private lazy var titulky = TitulkyCteni(
        onZmena: { [weak self] text in self?.onTitulek?(text) },
        onUkol: { [weak self] text, slozeny, ukol in self?.onUkol?(text, slozeny, ukol) })
    private lazy var decoder = H264Decoder { [weak self] pixelBuffer in
        if !Pozastaveni.aktivni { self?.titulky.precist(pixelBuffer) }   // ❚❚ Pozastavit: obraz se nečte
        ZaznamSnimku.shared.nabidni(pixelBuffer)
        DispatchQueue.main.async {
            self?.dekodovanychSnimku += 1
            self?.poslednaVelikost = CGSize(width: CVPixelBufferGetWidth(pixelBuffer), height: CVPixelBufferGetHeight(pixelBuffer))
        }
    }

    /// Co přišlo z PS5 a co z toho dekodér udělal – do záznamu při konci spojení.
    var poctyObrazu: String { decoder.pocty.popis }

    private final class Kontext: @unchecked Sendable {
        weak var vlastnik: Ps5Connection?
        /// Spojení ukončil ReCaption (odpojit): konec, který pak přijde, se už nehlásí – jinak by se spojení „ukončilo“
        /// podruhé a přepsalo naplánovaný další pokus kratším (PS5 pak hlásí „already in use“).
        var zastaveno = false
        /// Relace – pro žádost o klíčový snímek z fronty sítě.
        weak var relace: RpSpojeniPs5?
        /// Kdy se naposledy žádal klíčový snímek (s od startu systému) – nejvýš 1× za 1 s (Ps5Link.requestKey).
        var posledniKlic: TimeInterval = 0
        /// Snímky chodily, zatímco byla aplikace na pozadí (jen fronta sítě) – první snímek po návratu obnoví dekodér.
        var bylNaPozadi = false
        let onZmena: (Ps5SpojeniStav) -> Void
        init(onZmena: @escaping (Ps5SpojeniStav) -> Void) { self.onZmena = onZmena }
    }

    init(onZmena: @escaping (Ps5SpojeniStav) -> Void) {
        self.onZmena = onZmena
    }

    /// Spustí spojení. [resolution]: 1=360p, 2=540p, 3=720p, 4=1080p; [fps]: 30 nebo 60 (stejné jako na Androidu,
    /// 720p/30 (výchozí), 1080p na silném iPhonu – vybírá Ps5Model.vysokeRozliseni podle paměti jako core/Perf.kt.
    /// Podrobný záznam spojení (jako ps5-spojeni.txt na Androidu) – jde do hlášení; bez klíčů a PINu.
    static let zaznamKnihovny: URL = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("ps5-spojeni.txt")

    /// Záznam předchozího pokusu – nový pokus začíná prázdný soubor, a právě v prvním (spojeno, ale bez obrazu) bývá příčina.
    static let zaznamPredchozi: URL = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("ps5-spojeni-predchozi.txt")

    /// Posledních [radku] řádků záznamu knihovny ("" = žádný); [predchozi] = záznam minulého pokusu.
    static func konecZaznamu(radku: Int = 60, predchozi: Bool = false) -> String {
        guard let d = try? Data(contentsOf: predchozi ? zaznamPredchozi : zaznamKnihovny) else { return "" }
        let text = String(decoding: d.suffix(64 * 1024), as: UTF8.self)
        return text.split(separator: "\n", omittingEmptySubsequences: false).suffix(radku).joined(separator: "\n")
    }

    /// Proč PS5 poslední spojení odmítla (Ps5.Refusal: ACCOUNT, IN_USE, CRASH, VERSION, UNREACHABLE, UNKNOWN), když
    /// skončilo dřív, než se připojilo; "" = neodmítla. Důvod nese přímo konec relace (záznam se nečte).
    static var posledniOdmitnuti = ""

    func pripojit(host: Ps5Host, resolution: Int32 = 3, fps: Int32 = 30) {
        _ = decoder   // dekodér vytvořit tady, ne poprvé z fronty sítě
        // záznam se při každém pokusu přepíše – minulý se schová vedle (do hlášení)
        let fm = FileManager.default
        if fm.fileExists(atPath: Self.zaznamKnihovny.path) {
            try? fm.removeItem(at: Self.zaznamPredchozi)
            try? fm.moveItem(at: Self.zaznamKnihovny, to: Self.zaznamPredchozi)
        }
        Self.posledniOdmitnuti = ""
        onZmena(.pripojovani)
        let kontext = Kontext(onZmena: onZmena)
        kontext.vlastnik = self
        self.kontext = kontext
        let s = RpSpojeniPs5(host: host, rozliseni: resolution, fps: fps, souborZaznamu: Self.zaznamKnihovny,
            onPripojeno: {
                DispatchQueue.main.async { if !kontext.zastaveno { kontext.onZmena(.pripojeno) } }
            },
            onKod: { spatny in
                DispatchQueue.main.async { if !kontext.zastaveno { kontext.onZmena(.zadostOKod(spatnyKod: spatny)) } }
            },
            onSnimek: { data in
                // synchronně na frontě sítě
                guard let vlastnik = kontext.vlastnik, !kontext.zastaveno else { return true }
                let dekoder = vlastnik.decoder
                // krátký odchod z aplikace (Ps5Model.doPozadi): data přijímat, ale nedekódovat – iOS na pozadí dekodér nedá;
                // po návratu nový dekodér a klíčový snímek od PS5 (snímky mezi tím chybí)
                if Pozastaveni.naPozadi { kontext.bylNaPozadi = true; return true }
                if kontext.bylNaPozadi { kontext.bylNaPozadi = false; dekoder.poPozadi() }
                let dekodovano: Bool = data.withUnsafeBytes { raw in
                    guard let p = raw.bindMemory(to: UInt8.self).baseAddress else { return true }
                    return dekoder.zpracuj(p, data.count)
                }
                // dekodér se vyměnil a čeká na klíčový snímek: vyžádat ho od PS5 (jako Ps5Link.requestKey na Androidu)
                if dekoder.potrebujeKlic, let relace = kontext.relace {
                    let ted = ProcessInfo.processInfo.systemUptime
                    if ted - kontext.posledniKlic >= 1 {
                        kontext.posledniKlic = ted
                        _ = relace.klicovySnimek()
                        dekoder.klicVyzadan()
                    }
                }
                let delka = data.count
                DispatchQueue.main.async {
                    vlastnik.snimku += 1
                    vlastnik.poslednichBajtu = delka
                }
                return dekodovano
            },
            onKonec: { duvod, odmitnuti, _ in
                DispatchQueue.main.async {
                    if !kontext.zastaveno {
                        Ps5Connection.posledniOdmitnuti = odmitnuti
                        kontext.onZmena(.konec(duvod: duvod))
                    }
                }
            })
        kontext.relace = s
        spojeni = s
        s.start()
    }

    /// Čtyřmístný kód účtu, když si ho konzole vyžádala ([Ps5SpojeniStav.zadostOKod]).
    func zadatKod(_ pin: String) {
        spojeni?.kod(pin)
    }

    /// Ukončí spojení (konzoli se pošle DISCONNECT); konec se už nehlásí.
    func odpojit() {
        guard let s = spojeni else { return }
        spojeni = nil
        kontext?.zastaveno = true
        kontext = nil
        s.stop()
    }

    deinit { if spojeni != nil { odpojit() } }
}
