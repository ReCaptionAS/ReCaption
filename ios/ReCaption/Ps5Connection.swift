// Spojení s PS5 (díl 2, pokračování): vrstva nad plchiaki.h (pl_session_*), stejný postup jako Session na
// Androidu (app/src/main/java/com/metallic/chiaki/lib/Chiaki.kt + Ps5Link.kt). Snímky se rovnou dekódují
// (H264Decoder, VideoToolbox) – čtení titulků z obrazu a překlad (core/TextLogic…) jsou díl 3, až tohle
// ověří uživatel na skutečné PS5.

import Foundation
import CoreGraphics
import CoreVideo
import PlChiaki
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
    private var session: OpaquePointer?
    private var kontext: Unmanaged<Kontext>?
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

    private final class Kontext {
        weak var vlastnik: Ps5Connection?
        /// Spojení ukončil ReCaption (odpojit): konec od knihovny, který pak přijde, se už nehlásí – jinak by se
        /// spojení „ukončilo“ podruhé a přepsalo naplánovaný další pokus kratším (PS5 pak hlásí „already in use“).
        var zastaveno = false
        /// Relace knihovny (nastaví se před pl_session_start) – pro žádost o klíčový snímek z vlákna videa.
        var session: OpaquePointer?
        /// Kdy se naposledy žádal klíčový snímek (s od startu systému) – nejvýš 1× za 1 s (Ps5Link.requestKey).
        var posledniKlic: TimeInterval = 0
        let onZmena: (Ps5SpojeniStav) -> Void
        init(onZmena: @escaping (Ps5SpojeniStav) -> Void) { self.onZmena = onZmena }
    }

    init(onZmena: @escaping (Ps5SpojeniStav) -> Void) {
        self.onZmena = onZmena
    }

    /// Spustí spojení. [resolution]: 1=360p, 2=540p, 3=720p, 4=1080p; [fps]: 30 nebo 60 (stejné jako na Androidu,
    /// zatím napevno 720p/30 – výběr podle paměti zařízení jako core/Perf.kt přijde, až bude co měřit).
    /// Záznam knihovny chiaki-ng (jako ps5-spojeni.txt na Androidu) – z jeho konce se pozná důvod odmítnutí a jde do hlášení.
    static let zaznamKnihovny: URL = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("ps5-spojeni.txt")

    /// Záznam předchozího pokusu – nový pokus začíná prázdný soubor, a právě v prvním (spojeno, ale bez obrazu) bývá příčina.
    static let zaznamPredchozi: URL = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("ps5-spojeni-predchozi.txt")

    /// Posledních [radku] řádků záznamu knihovny ("" = žádný); [predchozi] = záznam minulého pokusu.
    static func konecZaznamu(radku: Int = 60, predchozi: Bool = false) -> String {
        guard let d = try? Data(contentsOf: predchozi ? zaznamPredchozi : zaznamKnihovny) else { return "" }
        let text = String(decoding: d.suffix(64 * 1024), as: UTF8.self)
        return text.split(separator: "\n", omittingEmptySubsequences: false).suffix(radku).joined(separator: "\n")
    }

    func pripojit(host: Ps5Host, resolution: Int32 = 3, fps: Int32 = 30) {
        _ = Ps5Knihovna.pripravena
        _ = decoder   // dekodér vytvořit tady, ne poprvé z vlákna knihovny
        // knihovna soubor záznamu při každém pokusu přepíše – minulý se schová vedle (do hlášení)
        let fm = FileManager.default
        if fm.fileExists(atPath: Self.zaznamKnihovny.path) {
            try? fm.removeItem(at: Self.zaznamPredchozi)
            try? fm.moveItem(at: Self.zaznamKnihovny, to: Self.zaznamPredchozi)
        }
        onZmena(.pripojovani)
        let kontext = Kontext(onZmena: onZmena)
        kontext.vlastnik = self
        let ukazatel = Unmanaged.passRetained(kontext)
        self.kontext = ukazatel

        var chyba: Int32 = 0
        let registKey = [UInt8](host.registKey)
        let morning = [UInt8](host.morning)
        let s: OpaquePointer? = host.ip.withCString { hostC in Self.zaznamKnihovny.path.withCString { logC in
            registKey.withUnsafeBufferPointer { regist in
                morning.withUnsafeBufferPointer { morn in
                    pl_session_create(true, hostC, regist.baseAddress, regist.count, morn.baseAddress, morn.count,
                                       resolution, fps, 0, logC, false,
                        { typ, hodnota, text, ctxPtr in
                            guard let ctxPtr else { return }
                            let kontext = Unmanaged<Kontext>.fromOpaque(ctxPtr).takeUnretainedValue()
                            let popis = text.map { String(cString: $0) } ?? ""
                            let stav: Ps5SpojeniStav
                            // PL_EVENT_* jsou (staré, bez typedef) importované do Swiftu jako Int, ne Int32 jako typ.
                            switch Int(typ) {
                            case PL_EVENT_CONNECTED: stav = .pripojeno
                            case PL_EVENT_LOGIN_PIN_REQUEST: stav = .zadostOKod(spatnyKod: hodnota == 1)
                            default: stav = .konec(duvod: popis)
                            }
                            DispatchQueue.main.async { if !kontext.zastaveno { kontext.onZmena(stav) } }
                        },
                        { buf, len, _, _, ctxPtr in
                            // Synchronně na vlákně knihovny – buf přestane platit, jakmile se vrátí false/true.
                            guard let ctxPtr, let buf else { return true }
                            let kontext = Unmanaged<Kontext>.fromOpaque(ctxPtr).takeUnretainedValue()
                            let dekodovano = kontext.vlastnik?.decoder.zpracuj(buf, len) ?? true
                            // dekodér se vyměnil a čeká na klíčový snímek: vyžádat ho od PS5 (jako Ps5Link.requestKey na Androidu)
                            if let dekoder = kontext.vlastnik?.decoder, dekoder.potrebujeKlic, !kontext.zastaveno,
                               let relace = kontext.session {
                                let ted = ProcessInfo.processInfo.systemUptime
                                if ted - kontext.posledniKlic >= 1 {
                                    kontext.posledniKlic = ted
                                    _ = pl_session_request_idr(relace)
                                    dekoder.klicVyzadan()
                                }
                            }
                            DispatchQueue.main.async {
                                kontext.vlastnik?.snimku += 1
                                kontext.vlastnik?.poslednichBajtu = len
                            }
                            return dekodovano
                        },
                        ukazatel.toOpaque(), &chyba)
                }
            }
        } }
        guard let s else {
            ukazatel.release(); self.kontext = nil
            onZmena(.konec(duvod: Ps5Knihovna.popisChyby(chyba)))
            return
        }
        session = s
        kontext.session = s
        // Spuštění se nepovedlo (vlákno knihovny nevzniklo): na Androidu konec spojení s chybou (Ps5Link.connect → failed),
        // tady dřív nic – aplikace by pak „připojovala“ navždy a žádný další pokus by nepřišel.
        let start = pl_session_start(s)
        if start != 0 {
            Zaznam.pis("PS5|knihovna nespustila spojení: " + Ps5Knihovna.popisChyby(start))
            session = nil
            kontext.session = nil
            self.kontext = nil
            pl_session_free(s)
            ukazatel.release()
            onZmena(.konec(duvod: Ps5Knihovna.popisChyby(start)))
        }
    }

    /// Čtyřmístný kód účtu, když si ho konzole vyžádala ([Ps5SpojeniStav.zadostOKod]).
    func zadatKod(_ pin: String) {
        guard let s = session else { return }
        pl_session_set_login_pin(s, pin)
    }

    /// Ukončí spojení. Uvolnění knihovny (join čeká na její vlákno) běží na pozadí, ať neblokuje UI.
    func odpojit() {
        guard let s = session else { return }
        session = nil
        let ukazatel = kontext
        kontext = nil
        ukazatel?.takeUnretainedValue().zastaveno = true
        _ = pl_session_stop(s)
        DispatchQueue.global(qos: .utility).async {
            _ = pl_session_join(s)
            pl_session_free(s)
            ukazatel?.release()
        }
    }

    deinit { if session != nil { odpojit() } }
}
