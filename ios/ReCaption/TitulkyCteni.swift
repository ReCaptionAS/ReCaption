// Čtení titulků z obrazu (díl 3 – viz ios/CTI-ME.md). Apple Vision na spodní třetině snímku, stejný výchozí
// předpoklad jako na úplném začátku Androidu, než přibyla automatika oblastí (core/StreamReader): „Čte se jen
// spodní třetina obrazu.“ Přečtený text jde přes Titulkovac (core/SubtitleTracker.kt přes Jadro), ať se stejný
// titulek neukazuje/nepřekládá znovu na každém snímku – volající (Ps5Connection) dostane jen skutečné změny.
// Řádky se skládají po mluvčích podle polohy stejně jako na Androidu (core/TextLogic.assemble přes Skladani v Jadro.kt).

import Foundation
import Vision
import CoreGraphics
import CoreVideo
import CoreImage
import ImageIO
import Jadro

final class TitulkyCteni {
    /// Fronta čtení – po zaseknutí (pojistka níž) se vymění za novou, zaseknutá dobíhá stranou a nic už nezmění.
    private var fronta: DispatchQueue
    /// Čtení dalšího snímku se nepřekrývá s předchozím – stejně jako na Androidu („čtení samo běží hned po sobě“).
    /// Kdy běžící čtení začalo (s od startu systému, nil = nečte se) a pořadí fronty – jen pod [zamekCteni].
    private var cteSeOd: TimeInterval?
    private var generace = 0
    private let zamekCteni = NSLock()
    private static let klicGenerace = DispatchSpecificKey<Int>()
    /// Pojistka jako na Androidu (TranslatorService.OCR_TIMEOUT_MS, OCRHANG|): čtení, které běží déle, se přeskočí
    /// a další snímek se čte na nové frontě s novým požadavkem. Hlášení iPhonu 28. 11. 2026: čtení stálo do konce spuštění
    /// beze stopy (Apple Vision `perform` nemá časový limit).
    static let pojistkaS: TimeInterval = 8
    private let titulkovac = Titulkovac()
    /// Volá se jen při skutečné změně: text k ukázání, nebo "" pro schování.
    let onZmena: (String) -> Void
    /// Úkol pod titulky (jen hry s pokyny v profilu): anglický úkol ("" = schovat), kde byl, a UkolHry k překladu.
    let onUkol: (String, SlozenyTitulek, UkolHry) -> Void
    /// Úkol hry – jedna instance na hru (pamatuje si, kde úkol bývá); jen z fronty čtení.
    private var ukolHry: UkolHry?
    /// Automatická oblast čtení (AutoZone jako na Androidu) – jen z fronty čtení.
    private let oblast = OblastCteni()

    /// Jak dlouho trvá jedno čtení titulků (ms, klouzavý průměr) – Domů „Čtení titulků: … ms“ jako na Androidu (h_speed).
    private static let zamekRychlosti = NSLock()
    private static var _rychlostMs = 0.0
    static var rychlostMs: Int {
        zamekRychlosti.lock(); defer { zamekRychlosti.unlock() }
        return Int(_rychlostMs.rounded())
    }
    private static func zapsatRychlost(_ ms: Double) {
        zamekRychlosti.lock()
        _rychlostMs = _rychlostMs == 0 ? ms : _rychlostMs * 0.8 + ms * 0.2
        zamekRychlosti.unlock()
    }
    /// Kolik snímků smyčka čtení zpracovala (jako frames na Androidu) – podle něj se pozná zpomalené čtení (PomaleCteni).
    private static var _precteno: Int64 = 0
    static var precteno: Int64 { zamekRychlosti.lock(); defer { zamekRychlosti.unlock() }; return _precteno }
    private static func pridatPrecteny() { zamekRychlosti.lock(); _precteno += 1; zamekRychlosti.unlock() }

    static func vynulovatRychlost() { zamekRychlosti.lock(); _rychlostMs = 0; zamekRychlosti.unlock() }

    /// Tip hry vlevo nahoře: anglický tip ("" = schovat) a TipyHry pro zprávu do TV.
    var onTip: ((String, TipyHry) -> Void)?
    /// Tipy hry – jedna instance na hru, pole tipu se čte nejvýš 1× za sekundu (jako startTip na Androidu).
    private var tipy: TipyHry?
    private var tipCtenV = 0.0

    /// Menu hry: 1 = nové / změněné menu, 2 = menu zavřené; MenuHry k překladu a zprávě do TV.
    var onMenu: ((Int, MenuHry) -> Void)?
    /// Menu hry – jedna instance na hru; čte se nejvýš 1× za 1,5 s (otevřené 1× za 0,4 s), jako checkMenu na Androidu.
    private var menu: MenuHry?
    private var menuCtenoV = 0.0
    /** Znak menu z jasu se měří nejvýš 1× za 0,3 s; po planém poplachu (znak byl, menu ne) 3 s nic (jako Android). */
    private var branaV = 0.0
    private var branaMinulaV = 0.0
    /// Telefon ve hře: 1 = nový obsah, 2 = telefon pryč; TelefonHry k překladu a zprávě do TV.
    var onTelefon: ((Int, TelefonHry) -> Void)?
    /// Telefon – jedna instance na hru; čte se 1× za s (ukázaný 1× za 0,6 s, rozpracovaný obsah hned), jako startPhone na Androidu.
    private var telefon: TelefonHry?
    private var telefonCtenV = 0.0
    /** Upozornění vpravo dole (SMS bez telefonu v ruce) – s volbou Překlad telefonu, nejvýš 1× za s (jako startNotice). */
    private var upozorneni = UpozorneniHry()
    private var upozorneniV = 0.0
    var onUpozorneni: ((Int, UpozorneniHry) -> Void)?
    /** Sledování telefonu ~10× za s, posun do TV nejvýš ~3× za s (jako Android). */
    private var sledovaniV = 0.0
    private var posunPoslanV = 0.0
    /// Menu vpravo dole: 1 = nový / změněný seznam, 2 = pryč; RohHry k překladu a zprávě do TV.
    var onRoh: ((Int, RohHry) -> Void)?
    /// Menu vpravo dole – jedna instance na hru a režim (volba Titulky → Hra), jen z fronty čtení.
    private var roh: RohHry?
    /// Je teď v TV titulek? (zavřené menu se nehledá, dokud se hraje s titulky – Android ov.isShown)
    private var titulekVidet = false

    init(onZmena: @escaping (String) -> Void, onUkol: @escaping (String, SlozenyTitulek, UkolHry) -> Void) {
        self.onZmena = onZmena
        self.onUkol = onUkol
        fronta = TitulkyCteni.novaFronta(0)
    }

    private static func novaFronta(_ g: Int) -> DispatchQueue {
        let q = DispatchQueue(label: "cz.recaption.titulky.\(g)", qos: .userInitiated)
        q.setSpecific(key: klicGenerace, value: g)
        return q
    }

    /// Běží tohle čtení na platné frontě? Na zaseknuté (kterou pojistka už nahradila) ne – když se probere, nic nemění.
    /// Vision volá dokončení dotazu synchronně ve vlákně `perform`, takže to platí i uvnitř dokončení.
    private var platne: Bool {
        zamekCteni.lock(); defer { zamekCteni.unlock() }
        return DispatchQueue.getSpecific(key: Self.klicGenerace) == generace
    }

    private func dokonceno() {
        zamekCteni.lock()
        if DispatchQueue.getSpecific(key: Self.klicGenerace) == generace { cteSeOd = nil }
        zamekCteni.unlock()
    }

    /// Kolik kol čtení skončilo v menu hry a kolikrát pojistka přeskočila zaseknuté čtení – do PERF| (Poslat vývojáři).
    private static var _menuKol: Int64 = 0
    private static var _zaseknuti: Int64 = 0
    static var menuKol: Int64 { zamekRychlosti.lock(); defer { zamekRychlosti.unlock() }; return _menuKol }
    static var zaseknuti: Int64 { zamekRychlosti.lock(); defer { zamekRychlosti.unlock() }; return _zaseknuti }
    private static func pridatMenuKolo() { zamekRychlosti.lock(); _menuKol += 1; _precteno += 1; zamekRychlosti.unlock() }
    private static func pridatZaseknuti() -> Int64 { zamekRychlosti.lock(); defer { zamekRychlosti.unlock() }; _zaseknuti += 1; return _zaseknuti }

    /// Pole tipu ve stejném snímku – vlastní dotaz Vision jen na pole tipu z profilu hry (TipyHry.vlevo…), souřadnice celého snímku.
    private func prectiTip(_ pixelBuffer: CVPixelBuffer, sirka: Int, vyska: Int, hra: String) {
        guard TipyVolba.shared.maTipy(hraId: hra), TipyNastaveni.zapnuto(hra: hra) else {
            if let t = tipy { tipy = nil; DispatchQueue.main.async { self.onTip?("", t) } }
            return
        }
        let ted = ProcessInfo.processInfo.systemUptime
        guard ted - tipCtenV >= 1 else { return }
        tipCtenV = ted
        if tipy?.hraId != hra { tipy = TipyHry(hraId: hra) }
        guard let t = tipy else { return }
        let zl = Double(t.vlevo), zt = Double(t.nahore), zr = Double(t.vpravo), zb = Double(t.dole)
        let w = Double(sirka), h = Double(vyska)
        let dotaz = VNRecognizeTextRequest { vysledek, _ in
            guard self.platne else { return }
            let radky: [RadekObrazu] = (vysledek.results as? [VNRecognizedTextObservation])?.compactMap { o in
                guard let text = o.topCandidates(1).first?.string else { return nil }
                let r = o.boundingBox
                let x0 = Double(r.minX), x1 = Double(r.maxX), y0 = Double(r.minY), y1 = Double(r.maxY)
                return RadekObrazu(text: text,
                                   left: Int32((zl + x0 * (zr - zl)) * w), top: Int32((zt + (1 - y1) * (zb - zt)) * h),
                                   right: Int32((zl + x1 * (zr - zl)) * w), bottom: Int32((zt + (1 - y0) * (zb - zt)) * h))
            } ?? []
            if let zmena = t.precti(radky: radky, sirka: Int32(sirka), vyska: Int32(vyska)) {
                DispatchQueue.main.async { self.onTip?(zmena, t) }
            }
        }
        dotaz.recognitionLevel = .accurate
        dotaz.usesLanguageCorrection = true
        dotaz.recognitionLanguages = ["en-US"]
        dotaz.regionOfInterest = CGRect(x: zl, y: 1 - zb, width: zr - zl, height: zb - zt)
        try? VNImageRequestHandler(cvPixelBuffer: pixelBuffer, options: [:]).perform([dotaz])
    }

    /// Barva každého slova řádku úkolu (jako askObjectiveColors na Androidu): rámeček slova z Vision → bez okrajů
    /// (NameColor.inset) → body YUV ze snímku (nejvýš ~48×16) → NameColor.fromSamples. Jen obraz se dvěma rovinami (NV12).
    private static func barvySlov(_ pozorovani: [VNRecognizedTextObservation], slozeny: SlozenyTitulek, ukol: UkolHry,
                                  pb: CVPixelBuffer, sirka: Int, vyska: Int, xo: Double, w: Double, oblastY: Double, h: Double)
        -> (slova: [String], barvy: [Int]) {
        guard CVPixelBufferIsPlanar(pb), CVPixelBufferGetPlaneCount(pb) >= 2 else { return ([], []) }
        let uNahore = Double(slozeny.ukolNahore) * Double(vyska), uDole = Double(slozeny.ukolDole) * Double(vyska)
        var slova: [String] = []
        var rameckyPx: [[Int]] = []
        for o in pozorovani {
            guard let kandidat = o.topCandidates(1).first else { continue }
            let r = o.boundingBox
            let top = oblastY + (1 - Double(r.maxY)) * h, bottom = oblastY + (1 - Double(r.minY)) * h
            // jen řádek(y) úkolu: svisle uvnitř rámečku úkolu ze skládání
            guard bottom > uNahore - 2, top < uDole + 2, slozeny.ukol.contains(kandidat.string.trimmingCharacters(in: .whitespaces)) else { continue }
            let text = kandidat.string
            var i = text.startIndex
            while i < text.endIndex, slova.count < 20 {
                guard let zac = text[i...].firstIndex(where: { !$0.isWhitespace }) else { break }
                let kon = text[zac...].firstIndex(where: { $0.isWhitespace }) ?? text.endIndex
                if let box = (try? kandidat.boundingBox(for: zac..<kon))?.boundingBox {
                    let l = Int(xo + Double(box.minX) * w), rr = Int(xo + Double(box.maxX) * w)
                    let t = Int(oblastY + (1 - Double(box.maxY)) * h), b = Int(oblastY + (1 - Double(box.minY)) * h)
                    slova.append(String(text[zac..<kon]))
                    rameckyPx.append([l, t, rr, b])
                }
                i = kon
            }
        }
        guard !slova.isEmpty else { return ([], []) }
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
        guard let yZ = CVPixelBufferGetBaseAddressOfPlane(pb, 0), let uvZ = CVPixelBufferGetBaseAddressOfPlane(pb, 1) else { return ([], []) }
        let yB = yZ.assumingMemoryBound(to: UInt8.self), uvB = uvZ.assumingMemoryBound(to: UInt8.self)
        let yRadek = CVPixelBufferGetBytesPerRowOfPlane(pb, 0), uvRadek = CVPixelBufferGetBytesPerRowOfPlane(pb, 1)
        let pw = CVPixelBufferGetWidthOfPlane(pb, 0), ph = CVPixelBufferGetHeightOfPlane(pb, 0)
        var barvy: [Int] = []
        for rm in rameckyPx {
            let vnitrek = ukol.okrajeSlova(l: Int32(rm[0]), t: Int32(rm[1]), r: Int32(rm[2]), b: Int32(rm[3])).map { Int(truncating: $0) }
            guard vnitrek.count == 4 else { barvy.append(-1); continue }
            let x0 = max(0, min(pw - 1, vnitrek[0])), x1 = max(x0 + 1, min(pw, vnitrek[2]))
            let y0 = max(0, min(ph - 1, vnitrek[1])), y1 = max(y0 + 1, min(ph, vnitrek[3]))
            let sx = max(1, (x1 - x0) / 48), sy = max(1, (y1 - y0) / 16)
            let n = ((x1 - x0) / sx + 1) * ((y1 - y0) / sy + 1)
            let ys = KotlinIntArray(size: Int32(n)), us = KotlinIntArray(size: Int32(n)), vs = KotlinIntArray(size: Int32(n))
            var k: Int32 = 0
            var yy = y0
            while yy < y1 {
                var xx = x0
                while xx < x1, k < n {
                    ys.set(index: k, value: Int32(yB[yy * yRadek + xx]))
                    let uv = (yy / 2) * uvRadek + (xx / 2) * 2
                    us.set(index: k, value: Int32(uvB[uv])); vs.set(index: k, value: Int32(uvB[uv + 1]))
                    k += 1; xx += sx
                }
                yy += sy
            }
            barvy.append(Int(ukol.barvaZBodu(ys: ys, us: us, vs: vs, n: k)))
        }
        return (slova, barvy)
    }

    /// Průměrný jas jasové roviny (NV12) v obdélníku v pixelech celého snímku (nejvýš ~32×8 bodů); -1 = nejde.
    private static func jas(_ pb: CVPixelBuffer, _ l: Int, _ t: Int, _ r: Int, _ b: Int) -> Int {
        guard CVPixelBufferIsPlanar(pb), let z = CVPixelBufferGetBaseAddressOfPlane(pb, 0) else { return -1 }
        let w = CVPixelBufferGetWidthOfPlane(pb, 0), h = CVPixelBufferGetHeightOfPlane(pb, 0)
        let radek = CVPixelBufferGetBytesPerRowOfPlane(pb, 0)
        let x0 = max(0, min(w - 1, l)), x1 = max(x0 + 1, min(w, r)), y0 = max(0, min(h - 1, t)), y1 = max(y0 + 1, min(h, b))
        let sx = max(1, (x1 - x0) / 32), sy = max(1, (y1 - y0) / 8)
        let p = z.assumingMemoryBound(to: UInt8.self)
        var soucet = 0, n = 0
        var y = y0
        while y < y1 { var x = x0; while x < x1 { soucet += Int(p[y * radek + x]); n += 1; x += sx }; y += sy }
        return n > 0 ? soucet / n : -1
    }

    /// Mřížka jasu [sloupcu]×[radku] z obdélníku [box] (zlomky) jako PhoneGate.sample / grayGrid na Androidu: z každého řádku
    /// mřížky jeden vodorovný řez jeho středem, bod = průměr jasu přes šířku políčka. nil = obraz bez rovin. Volající drží zámek.
    private static func mrizka(_ pb: CVPixelBuffer, _ box: [Double], sloupcu: Int, radku: Int) -> KotlinIntArray? {
        guard box.count == 4, sloupcu > 0, radku > 0, CVPixelBufferIsPlanar(pb), let z = CVPixelBufferGetBaseAddressOfPlane(pb, 0) else { return nil }
        let fw = CVPixelBufferGetWidthOfPlane(pb, 0), fh = CVPixelBufferGetHeightOfPlane(pb, 0)
        let radek = CVPixelBufferGetBytesPerRowOfPlane(pb, 0)
        let p = z.assumingMemoryBound(to: UInt8.self)
        let x0 = max(0, min(fw - 1, Int(box[0] * Double(fw)))), x1 = max(x0 + 1, min(fw, Int(box[2] * Double(fw))))
        let y0 = max(0, min(fh - 1, Int(box[1] * Double(fh)))), y1 = max(y0 + 1, min(fh, Int(box[3] * Double(fh))))
        let out = KotlinIntArray(size: Int32(sloupcu * radku))
        for r in 0..<radku {
            let y = min(fh - 1, y0 + (y1 - y0) * (2 * r + 1) / (2 * radku))
            for c in 0..<sloupcu {
                let a = x0 + (x1 - x0) * c / sloupcu
                let b = max(a + 1, x0 + (x1 - x0) * (c + 1) / sloupcu)
                var soucet = 0
                for x in a..<b { soucet += Int(p[y * radek + min(x, fw - 1)]) }
                out.set(index: Int32(r * sloupcu + c), value: Int32(soucet / (b - a)))
            }
        }
        return out
    }

    /// Body jasu řádku (mřížka 48×10 jako PhoneScreen.samples) z jasové roviny; prázdné = obraz bez rovin.
    private static func bodyJasu(_ pb: CVPixelBuffer, _ l: Int, _ t: Int, _ r: Int, _ b: Int) -> KotlinIntArray {
        guard CVPixelBufferIsPlanar(pb), let z = CVPixelBufferGetBaseAddressOfPlane(pb, 0) else { return KotlinIntArray(size: 0) }
        let w = CVPixelBufferGetWidthOfPlane(pb, 0), h = CVPixelBufferGetHeightOfPlane(pb, 0)
        let radek = CVPixelBufferGetBytesPerRowOfPlane(pb, 0)
        let x0 = max(0, min(w - 1, l)), x1 = max(x0 + 1, min(w, r)), y0 = max(0, min(h - 1, t)), y1 = max(y0 + 1, min(h, b))
        let sx = max(1, (x1 - x0) / 48), sy = max(1, (y1 - y0) / 10)
        let p = z.assumingMemoryBound(to: UInt8.self)
        var hodnoty: [Int32] = []
        var y = y0
        while y < y1 { var x = x0; while x < x1 { hodnoty.append(Int32(p[y * radek + x])); x += sx }; y += sy }
        let out = KotlinIntArray(size: Int32(hodnoty.count))
        for (i, v) in hodnoty.enumerated() { out.set(index: Int32(i), value: v) }
        return out
    }

    /// Jasový profil obdélníku (zlomky) jako PhoneMotion.profile: průměrný jas nejvýš 160 sloupců a 120 řádků.
    private static func profil(_ pb: CVPixelBuffer, _ box: [Double]) -> (sloupce: [KotlinInt], radky: [KotlinInt]) {
        guard box.count == 4, CVPixelBufferIsPlanar(pb) else { return ([], []) }
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
        guard let z = CVPixelBufferGetBaseAddressOfPlane(pb, 0) else { return ([], []) }
        let w = CVPixelBufferGetWidthOfPlane(pb, 0), h = CVPixelBufferGetHeightOfPlane(pb, 0)
        let radek = CVPixelBufferGetBytesPerRowOfPlane(pb, 0)
        let x0 = max(0, min(w - 1, Int(box[0] * Double(w)))), x1 = max(x0 + 1, min(w, Int(box[2] * Double(w))))
        let y0 = max(0, min(h - 1, Int(box[1] * Double(h)))), y1 = max(y0 + 1, min(h, Int(box[3] * Double(h))))
        let bw = x1 - x0, bh = y1 - y0
        let nc = min(160, bw), nr = min(120, bh)
        let p = z.assumingMemoryBound(to: UInt8.self)
        var sl = [Int](repeating: 0, count: nc), rd = [Int](repeating: 0, count: nr)
        for r in 0..<nr {
            let y = y0 + r * bh / nr
            for c in 0..<nc {
                let v = Int(p[y * radek + x0 + c * bw / nc])
                sl[c] += v; rd[r] += v
            }
        }
        return (sl.map { KotlinInt(int: Int32($0 / max(1, nr))) }, rd.map { KotlinInt(int: Int32($0 / max(1, nc))) })
    }

    /// Barvy bublin telefonu z tohoto snímku (jako withPhoneColors na Androidu): modrost každého odstavce, okraj příchozí
    /// bubliny proti pozadí displeje a modré body po řádcích sloupce telefonu → TelefonHry.obarvi. Jen při novém obsahu.
    private static func barvyTelefonu(_ pb: CVPixelBuffer, _ t: TelefonHry) {
        guard t.chceBarvy, CVPixelBufferIsPlanar(pb), CVPixelBufferGetPlaneCount(pb) >= 2 else { return }
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
        guard let yZ = CVPixelBufferGetBaseAddressOfPlane(pb, 0), let uvZ = CVPixelBufferGetBaseAddressOfPlane(pb, 1) else { return }
        let yB = yZ.assumingMemoryBound(to: UInt8.self), uvB = uvZ.assumingMemoryBound(to: UInt8.self)
        let yR = CVPixelBufferGetBytesPerRowOfPlane(pb, 0), uvR = CVPixelBufferGetBytesPerRowOfPlane(pb, 1)
        let bw = CVPixelBufferGetWidthOfPlane(pb, 0), bh = CVPixelBufferGetHeightOfPlane(pb, 0)
        // bod ARGB (BT.601, omezený rozsah – stejně jako core Yuv.pixel)
        func rgb(_ x: Int, _ y: Int) -> (Int, Int, Int) {
            let c = max(0, Int(yB[y * yR + x]) - 16) * 298
            let uv = (y / 2) * uvR + (x / 2) * 2
            let d = Int(uvB[uv]) - 128, e = Int(uvB[uv + 1]) - 128
            return (min(255, max(0, (c + 409 * e + 128) >> 8)), min(255, max(0, (c - 100 * d - 208 * e + 128) >> 8)), min(255, max(0, (c + 516 * d + 128) >> 8)))
        }
        func px(_ f: Float, _ n: Int) -> Int { max(0, min(n - 1, Int(Double(f) * Double(n)))) }
        let rm = t.ramecky().map { Float(truncating: $0) }
        let strany = Array(t.strany())
        let tb = t.telefonBox().map { Float(truncating: $0) }
        guard tb.count == 5 else { return }
        let (tl, tt, tr, tbot, lineH) = (tb[0], tb[1], tb[2], tb[3], tb[4])
        var boxy: [[Float]?] = []
        var i = 0
        while i + 3 < rm.count { boxy.append(rm[i] < 0 ? nil : Array(rm[i..<i + 4])); i += 4 }
        // modrost odstavců (mřížka 40×8 jako Android)
        var modre: [KotlinInt] = []
        for b in boxy {
            guard let b else { modre.append(KotlinInt(int: -1)); continue }
            let x0 = px(b[0], bw), x1 = max(x0 + 1, px(b[2], bw)), y0 = px(b[1], bh), y1 = max(y0 + 1, px(b[3], bh))
            let sx = max(1, (x1 - x0) / 40), sy = max(1, (y1 - y0) / 8)
            var body: [Int32] = []
            var y = y0
            while y < y1 { var x = x0; while x < x1 { let (r, g, bb) = rgb(x, y); body.append(Int32(bitPattern: UInt32(0xFF00_0000) | UInt32(r << 16 | g << 8 | bb))); x += sx }; y += sy }
            let pole = KotlinIntArray(size: Int32(body.count))
            for (k, v) in body.enumerated() { pole.set(index: Int32(k), value: v) }
            modre.append(KotlinInt(int: t.modrost(argb: pole)))
        }
        // okraj příchozí bubliny proti pozadí v mezeře mezi odstavci (medián)
        func luma(_ ax: Float, _ ay: Float, _ bx: Float, _ by: Float) -> Int? {
            let x0 = px(ax, bw), x1 = max(x0 + 1, px(bx, bw)), y0 = px(ay, bh), y1 = max(y0 + 1, px(by, bh))
            var s = 0, n = 0
            var y = y0
            while y < y1 { var x = x0; while x < x1 { let (r, g, b) = rgb(x, y); s += (r * 3 + g * 6 + b) / 10; n += 1; x += 1 }; y += 2 }
            return n == 0 ? nil : s / n
        }
        var zdvihy: [Int] = []
        if boxy.count > 1 {
            for k in 0..<(boxy.count - 1) {
                guard let b = boxy[k], k < strany.count, strany[k] != "c", b[0] - tl < (tr - tl) * 0.1, let n = boxy[k + 1],
                      n[1] - b[3] >= lineH * 0.5 else { continue }
                let mid = (b[3] + n[1]) / 2
                guard let pad = luma(b[0] - 0.009, b[1], b[0] - 0.004, b[3]),
                      let gap = luma(b[0] - 0.009, mid - 0.002, b[0] + 0.02, mid + 0.002) else { continue }
                zdvihy.append(pad - gap)
            }
        }
        zdvihy.sort()
        let zdvih = zdvihy.isEmpty ? Int(Int32.min) : zdvihy[zdvihy.count / 2]
        // modré body po řádcích sloupce telefonu (vlastní bubliny – i ty jen s emoji)
        let prah = Int(t.prahModre)
        let x0 = px(tl - 0.01, bw), x1 = max(x0 + 1, px(tr + 0.02, bw)), y0 = px(tt, bh), y1 = max(y0 + 1, px(tbot, bh))
        var ry: [KotlinFloat] = [], podil: [KotlinFloat] = [], od: [KotlinFloat] = [], po: [KotlinFloat] = []
        var y = y0
        while y < y1 {
            var n = 0, hit = 0, lo = x1, hi = x0
            var x = x0
            while x < x1 {
                let (r, g, b) = rgb(x, y)
                n += 1
                if b >= 60 && b - (r + g) / 2 >= prah { hit += 1; lo = min(lo, x); hi = max(hi, x) }
                x += 2
            }
            ry.append(KotlinFloat(float: Float(y) / Float(bh)))
            podil.append(KotlinFloat(float: n == 0 ? 0 : Float(hit) / Float(n)))
            od.append(KotlinFloat(float: Float(lo) / Float(bw))); po.append(KotlinFloat(float: Float(hi + 1) / Float(bw)))
            y += 2
        }
        t.obarvi(modre: modre, zdvih: Int32(clamping: zdvih), ry: ry, podil: podil, od: od, po: po)
    }

    private static let ciTelefon = CIContext()

    /// Bubliny jen s emoji jako malé JPEG (jako TvPhoneImages na Androidu: nejvýš 240 px, kvalita 60 %, dohromady nejvýš ~45 kB).
    private static func obrazkyTelefonu(_ pb: CVPixelBuffer, _ t: TelefonHry) {
        let r = t.obrazkyKVyrezu().map { Double(truncating: $0) }
        guard r.contains(where: { $0 >= 0 }) else { return }
        let obraz = CIImage(cvPixelBuffer: pb)
        let w = obraz.extent.width, h = obraz.extent.height
        var out: [String] = []
        var pouzito = 0
        var i = 0
        while i + 3 < r.count {
            defer { i += 4 }
            guard r[i] >= 0, r[i + 2] > r[i], r[i + 3] > r[i + 1] else { out.append(""); continue }
            // CIImage má počátek vlevo dole
            let vyrez = CGRect(x: r[i] * w, y: (1 - r[i + 3]) * h, width: (r[i + 2] - r[i]) * w, height: (r[i + 3] - r[i + 1]) * h)
            var kus = obraz.cropped(to: vyrez)
            if vyrez.width > 240 { let k = 240 / vyrez.width; kus = kus.transformed(by: CGAffineTransform(scaleX: k, y: k)) }
            let volby = [CIImageRepresentationOption(rawValue: kCGImageDestinationLossyCompressionQuality as String): 0.6]
            guard let jpeg = ciTelefon.jpegRepresentation(of: kus, colorSpace: CGColorSpaceCreateDeviceRGB(), options: volby) else { out.append(""); continue }
            let uri = "data:image/jpeg;base64," + jpeg.base64EncodedString()
            if pouzito + uri.count > 45_000 { out.append(""); continue }
            pouzito += uri.count
            out.append(uri)
        }
        t.nastavObrazky(uri: out)
    }

    /// Sledování telefonu mezi čteními: profil kolem telefonu proti profilu z čtení → plynulý posun panelu (3 = posun do TV).
    private func sledovatTelefon(_ pb: CVPixelBuffer) {
        guard let t = telefon else { return }
        let ted = ProcessInfo.processInfo.systemUptime
        guard ted - sledovaniV >= 0.1 else { return }
        sledovaniV = ted
        let box = t.sledovaniOblast().map { Double(truncating: $0) }
        guard box.count == 4 else { return }
        let p = Self.profil(pb, box)
        if t.krok(sloupce: p.sloupce, radky: p.radky), ted - posunPoslanV >= 0.33 {
            posunPoslanV = ted
            DispatchQueue.main.async { self.onTelefon?(3, t) }
        }
    }

    /// Upozornění vpravo dole: dotaz Vision na výřez PhoneNotice → UpozorneniHry (jen když se telefon nečte jako otevřený).
    private func prectiUpozorneni(_ pb: CVPixelBuffer, sirka: Int, vyska: Int, hra: String) {
        guard TelefonVolba.shared.maTelefon(hraId: hra), TelefonNastaveni.zapnuto(hra: hra), telefon?.ukazany != true else { return }
        let ted = ProcessInfo.processInfo.systemUptime
        guard ted - upozorneniV >= 1 else { return }
        upozorneniV = ted
        let u = upozorneni
        let z = u.oblast(hraId: hra).map { Double(truncating: $0) }
        guard z.count == 4 else { return }
        let w = Double(sirka), h = Double(vyska)
        var radky: [RadekTelefonu] = []
        let dotaz = VNRecognizeTextRequest { vysledek, _ in
            for o in (vysledek.results as? [VNRecognizedTextObservation]) ?? [] {
                guard let text = o.topCandidates(1).first?.string else { continue }
                let r = o.boundingBox
                radky.append(RadekTelefonu(text: text,
                    left: Int32((z[0] + Double(r.minX) * (z[2] - z[0])) * w), top: Int32((z[1] + (1 - Double(r.maxY)) * (z[3] - z[1])) * h),
                    right: Int32((z[0] + Double(r.maxX) * (z[2] - z[0])) * w), bottom: Int32((z[1] + (1 - Double(r.minY)) * (z[3] - z[1])) * h),
                    sklon: 0, body: KotlinIntArray(size: 0)))
            }
        }
        dotaz.recognitionLevel = .accurate
        dotaz.usesLanguageCorrection = true
        dotaz.recognitionLanguages = ["en-US"]
        dotaz.regionOfInterest = CGRect(x: z[0], y: 1 - z[3], width: z[2] - z[0], height: z[3] - z[1])
        try? VNImageRequestHandler(cvPixelBuffer: pb, options: [:]).perform([dotaz])
        guard platne else { return }
        let zmena = Int(u.precti(radky: radky, sirka: Int32(sirka), vyska: Int32(vyska), hraId: hra))
        if zmena != 0 {
            Zaznam.pis("NOTICE|" + (zmena == 2 ? "off" : "show"))
            DispatchQueue.main.async { self.onUpozorneni?(zmena, u) }
        }
    }

    /// Telefon ve hře: dotaz Vision na výřez kolem telefonu (PhoneZone), řádky se sklonem a body jasu → TelefonHry.
    private func prectiTelefon(_ pb: CVPixelBuffer, sirka: Int, vyska: Int, hra: String) {
        guard TelefonVolba.shared.maTelefon(hraId: hra), TelefonNastaveni.zapnuto(hra: hra) else {
            if let t = telefon { telefon = nil; if t.ukazany { DispatchQueue.main.async { self.onTelefon?(2, t) } } }
            return
        }
        if telefon?.hraId != hra { telefon = TelefonHry(hraId: hra) }
        guard let t = telefon else { return }
        let ted = ProcessInfo.processInfo.systemUptime
        guard t.ceka || ted - telefonCtenV >= (t.ukazany ? 0.6 : 1.0) else { return }
        telefonCtenV = ted
        // brána „telefon je otevřený“ (PhoneGate jako na Androidu): ikona ovládání vpravo dole a světlý displej – jen z jasu.
        // Bez otevřeného telefonu se nečte vůbec (při jízdě se jinak jako telefon četly nápisy nad silnicí).
        let ib = t.branaIkona(sirka: Int32(sirka), vyska: Int32(vyska)).map { Double(truncating: $0) }
        let db = t.branaDisplej().map { Double(truncating: $0) }
        guard ib.count == 5, db.count == 6 else { return }
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        let n = Int(ib[4])
        let ikona = Self.mrizka(pb, Array(ib[0..<4]), sloupcu: n, radku: n).map { t.ikona(mrizka: $0, n: Int32(n)) } ?? false
        let displej = ikona ? Self.mrizka(pb, Array(db[0..<4]), sloupcu: Int(db[4]), radku: Int(db[5])) ?? KotlinIntArray(size: 0) : KotlinIntArray(size: 0)
        CVPixelBufferUnlockBaseAddress(pb, .readOnly)
        if t.branaKontrola(ikona: ikona, displej: displej, sirka: Int32(sirka), vyska: Int32(vyska), roh: roh) {
            Zaznam.pis("PHONEP|brana|" + t.branaPopis)
        }
        guard t.otevreny else {
            if t.zavreno() { Zaznam.pis("PHONEP|off|brana"); DispatchQueue.main.async { self.onTelefon?(2, t) } }
            return
        }
        let z = t.oblast(nyni: Int64(ted * 1000)).map { Double(truncating: $0) }
        guard z.count == 4, z[2] > z[0], z[3] > z[1] else { return }
        let w = Double(sirka), h = Double(vyska)
        var radky: [RadekTelefonu] = []
        let dotaz = VNRecognizeTextRequest { vysledek, _ in
            CVPixelBufferLockBaseAddress(pb, .readOnly)
            defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
            for o in (vysledek.results as? [VNRecognizedTextObservation]) ?? [] {
                guard let text = o.topCandidates(1).first?.string else { continue }
                let r = o.boundingBox
                let l = Int((z[0] + Double(r.minX) * (z[2] - z[0])) * w), rr = Int((z[0] + Double(r.maxX) * (z[2] - z[0])) * w)
                let tt = Int((z[1] + (1 - Double(r.maxY)) * (z[3] - z[1])) * h), b = Int((z[1] + (1 - Double(r.minY)) * (z[3] - z[1])) * h)
                // sklon z horních rohů (Vision má y nahoru): o kolik bodů klesne účaří na bod šířky – natočený telefon při chůzi
                let dx = Double(o.topRight.x - o.topLeft.x) * (z[2] - z[0]) * w
                let dy = -Double(o.topRight.y - o.topLeft.y) * (z[3] - z[1]) * h
                let sklon = dx > 8 ? Float(dy / dx) : 0
                radky.append(RadekTelefonu(text: text, left: Int32(l), top: Int32(tt), right: Int32(rr), bottom: Int32(b),
                                           sklon: sklon, body: Self.bodyJasu(pb, l, tt, rr, b)))
            }
        }
        dotaz.recognitionLevel = .accurate
        dotaz.usesLanguageCorrection = true
        dotaz.recognitionLanguages = ["en-US"]
        dotaz.regionOfInterest = CGRect(x: z[0], y: 1 - z[3], width: z[2] - z[0], height: z[3] - z[1])
        try? VNImageRequestHandler(cvPixelBuffer: pb, options: [:]).perform([dotaz])
        guard platne else { return }
        let zmena = Int(t.precti(radky: radky, sirka: Int32(sirka), vyska: Int32(vyska), nyni: Int64(ted * 1000)))
        // nový obsah: barvy bublin z téhož snímku (vlastní / příchozí zpráva)
        if zmena == 1 { Self.barvyTelefonu(pb, t); Self.obrazkyTelefonu(pb, t) }
        // profil kolem telefonu z téhož snímku jako čtení – základ pro sledování pohybu
        let po = t.profilOblast().map { Double(truncating: $0) }
        if po.count == 4 { let p = Self.profil(pb, po); t.nastavProfil(sloupce: p.sloupce, radky: p.radky) }
        if zmena != 0 {
            Zaznam.pis("PHONEP|" + (zmena == 2 ? "off" : zmena == 3 ? "nacita|false" : "new|radku=\(radky.count)"))
            DispatchQueue.main.async { self.onTelefon?(zmena, t) }
        }
    }

    /// Menu hry: vlastní dotaz Vision na horní část snímku (otevřené menu celý snímek – dole je patička), řádky a slova
    /// s jasem pod písmem → MenuHry (core/GameMenu). Vrací true, když je menu otevřené – titulky se pak nečtou.
    private func prectiMenu(_ pb: CVPixelBuffer, sirka: Int, vyska: Int, hra: String) -> Bool {
        guard MenuVolba.shared.maMenu(hraId: hra), MenuNastaveni.zapnuto(hra: hra) else {
            if let m = menu { menu = nil; if m.otevrene { DispatchQueue.main.async { self.onMenu?(2, m) } } }
            return false
        }
        if menu?.hraId != hra { menu = MenuHry(hraId: hra) }
        guard let m = menu else { return false }
        let ted = ProcessInfo.processInfo.systemUptime
        // jas obdélníků (zlomky po čtyřech) z jasové roviny tohoto snímku
        func jasy(_ r: [Double]) -> [KotlinInt] {
            CVPixelBufferLockBaseAddress(pb, .readOnly)
            defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
            var out: [KotlinInt] = []
            var i = 0
            while i + 3 < r.count {
                out.append(KotlinInt(int: Int32(Self.jas(pb, Int(r[i] * Double(sirka)), Int(r[i + 1] * Double(vyska)),
                                                        Int(r[i + 2] * Double(sirka)), Int(r[i + 3] * Double(vyska))))))
                i += 4
            }
            return out
        }
        // znak menu z jasu (menu zleva / panel mise): zavřené menu se pak čte hned, i když je v TV titulek
        var znak = false
        if (!m.otevrene && ted - branaMinulaV > 3 && ted - branaV >= 0.3) || m.druh == "pause" {
            branaV = ted
            let b = m.brana().map { Double(truncating: $0) }
            if b.count >= 4, m.znakMenu(jasy: jasy(b), nyni: Int64(ted * 1000)), !m.otevrene { znak = true; menuCtenoV = 0 }
        }
        // Nastavení: posun bílého pruhu v seznamu voleb = nový popis → číst hned
        let hl = m.hlidat().map { Double(truncating: $0) }
        if hl.count >= 4, m.posunVolby(jasy: jasy(hl)) { menuCtenoV = 0 }
        // otevřené menu: výběr podle jasu na každém snímku (jako menuFast na Androidu) – posun se ukáže hned, bez čtení
        if m.otevrene {
            let r = m.vzorky().map { Double(truncating: $0) }
            if r.count >= 4 {
                CVPixelBufferLockBaseAddress(pb, .readOnly)
                var jasy: [KotlinInt] = []
                var i = 0
                while i + 3 < r.count {
                    jasy.append(KotlinInt(int: Int32(Self.jas(pb, Int(r[i] * Double(sirka)), Int(r[i + 1] * Double(vyska)),
                                                         Int(r[i + 2] * Double(sirka)), Int(r[i + 3] * Double(vyska))))))
                    i += 4
                }
                CVPixelBufferUnlockBaseAddress(pb, .readOnly)
                let nyni = Int64(ted * 1000)
                if m.rychle(jasy: jasy, nyni: nyni) { DispatchQueue.main.async { self.onMenu?(1, m) } }
                if m.mizi(nyni: nyni) { menuCtenoV = 0 }
            }
        }
        guard ted - menuCtenoV >= (m.otevrene ? 0.4 : 1.5) else { return m.otevrene }
        if !m.otevrene, titulekVidet, !znak { return false }
        menuCtenoV = ted
        let cast = m.otevrene ? 1.0 : 0.6
        let w = Double(sirka), h = Double(vyska)
        var radky: [RadekMenu] = []
        let dotaz = VNRecognizeTextRequest { vysledek, _ in
            CVPixelBufferLockBaseAddress(pb, .readOnly)
            defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
            // rámečky normalizované k oblasti (horní [cast] snímku), počátek vlevo dole → pixely celého snímku, počátek nahoře
            func px(_ r: CGRect) -> (Int, Int, Int, Int) {
                (Int(Double(r.minX) * w), Int((1 - Double(r.maxY)) * cast * h), Int(Double(r.maxX) * w), Int((1 - Double(r.minY)) * cast * h))
            }
            for o in (vysledek.results as? [VNRecognizedTextObservation]) ?? [] {
                guard let k = o.topCandidates(1).first else { continue }
                let (l, t, r, b) = px(o.boundingBox)
                var slova: [SlovoMenu] = []
                let text = k.string
                var i = text.startIndex
                while i < text.endIndex {
                    guard let zac = text[i...].firstIndex(where: { !$0.isWhitespace }) else { break }
                    let kon = text[zac...].firstIndex(where: { $0.isWhitespace }) ?? text.endIndex
                    if let box = (try? k.boundingBox(for: zac..<kon))?.boundingBox {
                        let (sl, st, sr, sb) = px(box)
                        let pod = MenuVolba.shared.pod(top: Int32(st), bottom: Int32(sb)).map { Int(truncating: $0) }
                        let j = pod.count == 2 ? Self.jas(pb, sl, pod[0], sr, pod[1]) : -1
                        slova.append(SlovoMenu(text: String(text[zac..<kon]), left: Int32(sl), top: Int32(st), right: Int32(sr), bottom: Int32(sb), jas: Int32(j)))
                    }
                    i = kon
                }
                radky.append(RadekMenu(text: text, left: Int32(l), top: Int32(t), right: Int32(r), bottom: Int32(b),
                                       jas: Int32(Self.jas(pb, l, t, r, b)), slova: slova))
            }
        }
        dotaz.recognitionLevel = .accurate
        dotaz.usesLanguageCorrection = false
        dotaz.recognitionLanguages = ["en-US"]
        dotaz.regionOfInterest = CGRect(x: 0, y: 1 - cast, width: 1, height: cast)
        try? VNImageRequestHandler(cvPixelBuffer: pb, options: [:]).perform([dotaz])
        guard platne else { return true }
        let nyni = Int64(ted * 1000)
        let zmena = Int(m.precti(radky: radky, sirka: Int32(sirka), vyska: Int32(vyska), nyni: nyni))
        if znak, !m.otevrene { branaMinulaV = ted }   // planý poplach: znak byl, menu se nenašlo
        if zmena != 0 {
            Zaznam.pis("MENU|" + (zmena == 2 ? "off" : m.druh))
            DispatchQueue.main.async { self.onMenu?(zmena, m) }
        }
        return m.otevrene
    }

    /// Nejsvětlejší body písma v obdélníku (90. percentil jasu, nejvýš ~48×10 bodů) jako brightP90 na Androidu – šedé
    /// (nedostupné) položky menu vpravo dole se poznají podle něj; -1 = nejde. Volající drží zámek snímku.
    private static func jas90(_ pb: CVPixelBuffer, _ l: Int, _ t: Int, _ r: Int, _ b: Int) -> Int {
        guard CVPixelBufferIsPlanar(pb), let z = CVPixelBufferGetBaseAddressOfPlane(pb, 0) else { return -1 }
        let w = CVPixelBufferGetWidthOfPlane(pb, 0), h = CVPixelBufferGetHeightOfPlane(pb, 0)
        let radek = CVPixelBufferGetBytesPerRowOfPlane(pb, 0)
        let x0 = max(0, min(w - 1, l)), x1 = max(x0 + 1, min(w, r)), y0 = max(0, min(h - 1, t)), y1 = max(y0 + 1, min(h, b))
        let sx = max(1, (x1 - x0) / 48), sy = max(1, (y1 - y0) / 10)
        let p = z.assumingMemoryBound(to: UInt8.self)
        var hist = [Int](repeating: 0, count: 256)
        var n = 0
        var y = y0
        while y < y1 { var x = x0; while x < x1 { hist[Int(p[y * radek + x])] += 1; n += 1; x += sx }; y += sy }
        guard n > 0 else { return -1 }
        var zbyva = n - (n * 9) / 10
        for v in stride(from: 255, through: 0, by: -1) { zbyva -= hist[v]; if zbyva <= 0 { return v } }
        return 0
    }

    /// Menu vpravo dole (jako startCorner / checkCorner na Androidu): levná brána z jasu políček (RohHry.cist), pak dotaz Vision
    /// jen na výřez vpravo dole, řádky a slova s jasem písma → RohHry (core/CornerPrompts).
    private func prectiRoh(_ pb: CVPixelBuffer, sirka: Int, vyska: Int, hra: String) {
        let rezim = RohNastaveni.rezim(hra: hra)
        guard rezim > 0, RohVolba.shared.maRoh(hraId: hra) else {
            if let r = roh { roh = nil; if r.ukazany { DispatchQueue.main.async { self.onRoh?(2, r) } } }
            return
        }
        if roh?.hraId != hra || roh?.rezim != Int32(rezim) {
            if let r = roh, r.ukazany { DispatchQueue.main.async { self.onRoh?(2, r) } }
            roh = RohHry(hraId: hra, rezim: Int32(rezim))
        }
        guard let r = roh else { return }
        let nyni = Int64(ProcessInfo.processInfo.systemUptime * 1000)
        let o = r.otisk().map { Double(truncating: $0) }
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        var jasy: [KotlinInt] = []
        var i = 0
        while i + 3 < o.count {
            jasy.append(KotlinInt(int: Int32(Self.jas(pb, Int(o[i] * Double(sirka)), Int(o[i + 1] * Double(vyska)),
                                                     Int(o[i + 2] * Double(sirka)), Int(o[i + 3] * Double(vyska))))))
            i += 4
        }
        CVPixelBufferUnlockBaseAddress(pb, .readOnly)
        guard r.cist(jasy: jasy, nyni: nyni) else { return }
        let zl = Double(r.vlevo), zt = Double(r.nahore)
        let w = Double(sirka), h = Double(vyska)
        var radky: [RadekMenu] = []
        let dotaz = VNRecognizeTextRequest { vysledek, _ in
            CVPixelBufferLockBaseAddress(pb, .readOnly)
            defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
            // rámečky normalizované k výřezu (vpravo dole), počátek vlevo dole → pixely celého snímku, počátek nahoře
            func px(_ b: CGRect) -> (Int, Int, Int, Int) {
                (Int((zl + Double(b.minX) * (1 - zl)) * w), Int((zt + (1 - Double(b.maxY)) * (1 - zt)) * h),
                 Int((zl + Double(b.maxX) * (1 - zl)) * w), Int((zt + (1 - Double(b.minY)) * (1 - zt)) * h))
            }
            for ob in (vysledek.results as? [VNRecognizedTextObservation]) ?? [] {
                guard let k = ob.topCandidates(1).first else { continue }
                let (l, t, rr, b) = px(ob.boundingBox)
                var slova: [SlovoMenu] = []
                let text = k.string
                var j = text.startIndex
                while j < text.endIndex {
                    guard let zac = text[j...].firstIndex(where: { !$0.isWhitespace }) else { break }
                    let kon = text[zac...].firstIndex(where: { $0.isWhitespace }) ?? text.endIndex
                    if let box = (try? k.boundingBox(for: zac..<kon))?.boundingBox {
                        let (sl, st, sr, sb) = px(box)
                        slova.append(SlovoMenu(text: String(text[zac..<kon]), left: Int32(sl), top: Int32(st), right: Int32(sr), bottom: Int32(sb),
                                               jas: Int32(Self.jas90(pb, sl, st, sr, sb))))
                    }
                    j = kon
                }
                radky.append(RadekMenu(text: text, left: Int32(l), top: Int32(t), right: Int32(rr), bottom: Int32(b),
                                       jas: Int32(Self.jas90(pb, l, t, rr, b)), slova: slova))
            }
        }
        dotaz.recognitionLevel = .accurate
        dotaz.usesLanguageCorrection = false
        dotaz.recognitionLanguages = ["en-US"]
        dotaz.regionOfInterest = CGRect(x: zl, y: 0, width: 1 - zl, height: 1 - zt)
        try? VNImageRequestHandler(cvPixelBuffer: pb, options: [:]).perform([dotaz])
        guard platne else { return }
        let zmena = Int(r.precti(radky: radky, sirka: Int32(sirka), vyska: Int32(vyska)))
        if zmena != 0 {
            Zaznam.pis("CORNER|" + (zmena == 2 ? "off" : "show|" + r.popis()))
            DispatchQueue.main.async { self.onRoh?(zmena, r) }
        }
    }

    /// Body YUV obdélníku jména (nejvýš ~48×16 jako StreamReader.sampleColor) → BarvyJmenZObrazu.zapis; vrací naučenou barvu.
    private static func barvaJmena(_ pb: CVPixelBuffer, jmeno: String, _ o: [Int]) -> String {
        guard CVPixelBufferIsPlanar(pb), CVPixelBufferGetPlaneCount(pb) >= 2 else { return "" }
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
        guard let yZ = CVPixelBufferGetBaseAddressOfPlane(pb, 0), let uvZ = CVPixelBufferGetBaseAddressOfPlane(pb, 1) else { return "" }
        let yB = yZ.assumingMemoryBound(to: UInt8.self), uvB = uvZ.assumingMemoryBound(to: UInt8.self)
        let yR = CVPixelBufferGetBytesPerRowOfPlane(pb, 0), uvR = CVPixelBufferGetBytesPerRowOfPlane(pb, 1)
        let pw = CVPixelBufferGetWidthOfPlane(pb, 0), ph = CVPixelBufferGetHeightOfPlane(pb, 0)
        let x0 = max(0, min(pw - 1, o[0])), x1 = max(x0 + 1, min(pw, o[2])), y0 = max(0, min(ph - 1, o[1])), y1 = max(y0 + 1, min(ph, o[3]))
        let sx = max(1, (x1 - x0) / 48), sy = max(1, (y1 - y0) / 16)
        let n = ((x1 - x0) / sx + 1) * ((y1 - y0) / sy + 1)
        let ys = KotlinIntArray(size: Int32(n)), us = KotlinIntArray(size: Int32(n)), vs = KotlinIntArray(size: Int32(n))
        var k: Int32 = 0
        var yy = y0
        while yy < y1 {
            var xx = x0
            while xx < x1, k < n {
                ys.set(index: k, value: Int32(yB[yy * yR + xx]))
                let uv = (yy / 2) * uvR + (xx / 2) * 2
                us.set(index: k, value: Int32(uvB[uv])); vs.set(index: k, value: Int32(uvB[uv + 1]))
                k += 1; xx += sx
            }
            yy += sy
        }
        return BarvyJmenZObrazu.shared.zapis(jmeno: jmeno, ys: ys, us: us, vs: vs, n: k)
    }

    func precist(_ pixelBuffer: CVPixelBuffer) {
        let ted = ProcessInfo.processInfo.systemUptime
        zamekCteni.lock()
        if let od = cteSeOd {
            guard ted - od >= Self.pojistkaS else { zamekCteni.unlock(); return }
            // čtení se zaseklo: kolo přeskočit, další snímek číst na nové frontě (zaseknutá dobíhá stranou a nic nezmění)
            generace += 1
            cteSeOd = nil
            fronta = Self.novaFronta(generace)
            zamekCteni.unlock()
            let n = Self.pridatZaseknuti()
            if n <= 5 || n % 10 == 0 { Zaznam.pis("OCRHANG|čtení běží \(Int(ted - od)) s · kolo přeskočeno, nové čtení (\(n)×)") }
            return
        }
        cteSeOd = ted
        let q = fronta
        zamekCteni.unlock()
        let sirka = CVPixelBufferGetWidth(pixelBuffer)
        let vyska = CVPixelBufferGetHeight(pixelBuffer)
        q.async { [weak self] in
            defer { self?.dokonceno() }
            guard let self else { return }
            // menu hry má přednost: otevřené menu = titulky ani tip se nečtou (jako checkMenu na Androidu); kolo se počítá
            // (dřív ne – hlídání zpomalení pak vidělo zastavené čtení)
            if self.prectiMenu(pixelBuffer, sirka: sirka, vyska: vyska, hra: UserDefaults.standard.string(forKey: "hra_id") ?? "") {
                if self.platne { Self.pridatMenuKolo() }
                return
            }
            guard self.platne else { return }
            // oblast čtení (zlomky obrazu, počátek vlevo nahoře) – automatika jako na Androidu
            let ol = Double(self.oblast.vlevo), ot = Double(self.oblast.nahore)
            let orr = Double(self.oblast.vpravo), ob = Double(self.oblast.dole)
            let oblastY = Int(Double(vyska) * ot)
            let vyskaOblasti = max(1, Int(Double(vyska) * ob) - oblastY)
            let pozadavek = VNRecognizeTextRequest { vysledek, _ in
                guard self.platne else { return }
                // Rámečky jsou normalizované k oblasti čtení (regionOfInterest), počátek vlevo dole → x v pixelech celého
                // snímku (Skladani porovnává se středem obrazu), y v pixelech oblasti s počátkem nahoře (oblastY níž).
                let w = Double(sirka) * (orr - ol), xo = Double(sirka) * ol, h = Double(vyskaOblasti)
                let oblastYd = Double(oblastY)
                let radky: [RadekObrazu] = (vysledek.results as? [VNRecognizedTextObservation])?.compactMap { o in
                    guard let text = o.topCandidates(1).first?.string else { return nil }
                    let r = o.boundingBox   // CGFloat → Double, ať se nemíchají typy
                    let x0 = Double(r.minX), x1 = Double(r.maxX), y0 = Double(r.minY), y1 = Double(r.maxY)
                    return RadekObrazu(text: text, left: Int32(xo + x0 * w), top: Int32((1 - y1) * h),
                                       right: Int32(xo + x1 * w), bottom: Int32((1 - y0) * h))
                } ?? []
                // Skládání po mluvčích, hlášky a menu vybrané hry pryč – jako na Androidu (Skladani v Jadro.kt).
                let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
                if self.ukolHry?.hraId != hra { self.ukolHry = UkolHry(hraId: hra) }
                let ukol = self.ukolHry
                let slozeny = Skladani.shared.slozit(radky: radky, sirka: Int32(sirka), vyska: Int32(vyska),
                                                     oblastY: Int32(oblastY), hraId: hra,
                                                     ukolNahore: ukol?.nahore ?? -1)
                // automatika oblasti: zapamatovat výšku titulků, po dlouhé době bez nich hledat znovu
                let nyni = Int64(ProcessInfo.processInfo.systemUptime * 1000)
                if !slozeny.text.isEmpty, slozeny.nahore >= 0 {
                    if self.oblast.titulek(nahore: slozeny.nahore, dole: slozeny.dole, nyni: nyni) { Zaznam.pis("ZONE|\(self.oblast.nahore)") }
                } else if self.oblast.tik(nyni: nyni) {
                    Zaznam.pis("ZONE|hledám znovu")
                }
                // úkol pod titulky zvlášť – jen změny, jako ObjectiveTracker na Androidu
                // volba Titulky → Hra „Úkol pod titulky“ vypnutá = úkol se nečte (zobrazený se schová přes Hide trackeru)
                let ukolText = UkolVolba.zapnuto(hra: hra) ? slozeny.ukol : ""
                if let ukol, ukol.zapnuto, let zmenaUkolu = ukol.aktualizuj(text: ukolText, nahore: slozeny.ukolNahore) {
                    // barvy i kvůli sběru textů (úkol se značkami barevné části), ukazují se jen s barevnými slovy
                    if !zmenaUkolu.isEmpty, UkolVolba.barvy || Repliky.zapnuto {
                        let pozorovani = (vysledek.results as? [VNRecognizedTextObservation]) ?? []
                        let b = Self.barvySlov(pozorovani, slozeny: slozeny, ukol: ukol, pb: pixelBuffer,
                                               sirka: sirka, vyska: vyska, xo: xo, w: w, oblastY: oblastYd, h: h)
                        UkolBarvy.nastav(b.slova, b.barvy)
                    } else {
                        UkolBarvy.nastav([], [])
                    }
                    DispatchQueue.main.async { self.onUkol(zmenaUkolu, slozeny, ukol) }
                }
                // barvy jmen mluvčích z obrazu (jen řádky ukázaného titulku, jméno nejvýš 1× za 3 s, jistá barva už ne)
                if !slozeny.text.isEmpty, VzhledNastaveni.jmena {
                    let nyniMs = Int64(ProcessInfo.processInfo.systemUptime * 1000)
                    for r in radky {
                        let jmeno = BarvyJmenZObrazu.shared.jmenoKMereni(radek: r.text, titulek: slozeny.text, nyni: nyniMs)
                        guard !jmeno.isEmpty else { continue }
                        // rámeček řádku je v pixelech oblasti (y od oblastY) → celý snímek
                        let o = BarvyJmenZObrazu.shared.oblast(radek: r.text, jmeno: jmeno, left: r.left, top: r.top + Int32(oblastY),
                                                               right: r.right, bottom: r.bottom + Int32(oblastY)).map { Int(truncating: $0) }
                        guard o.count == 4 else { continue }
                        let hex = Self.barvaJmena(pixelBuffer, jmeno: jmeno, o)
                        if !hex.isEmpty { Zaznam.pis("COLOR|\(jmeno)|\(hex)") }
                    }
                }
                guard let zmena = self.titulkovac.precti(radek: slozeny.text) else { return }
                self.titulekVidet = !zmena.isEmpty
                // kde byl anglický titulek – poloha pruhu v TV (přes titulky / těsně nad)
                if !zmena.isEmpty { PolohaTitulku.posledni = slozeny }
                DispatchQueue.main.async { self.onZmena(zmena) }
            }
            pozadavek.recognitionLevel = .accurate
            pozadavek.usesLanguageCorrection = true
            // jazyk titulků ve hře („Překládat z“); když ho Vision v tomhle iOS neumí, pozná jazyk sám
            let jazyk = JazykTitulku.vision
            if jazyk == "en-US" || ((try? pozadavek.supportedRecognitionLanguages()) ?? []).contains(jazyk) {
                pozadavek.recognitionLanguages = [jazyk]
            } else {
                pozadavek.automaticallyDetectsLanguage = true
            }
            // Vision má (0,0) vlevo dole, normalizované – oblast čtení převedená z počátku nahoře.
            pozadavek.regionOfInterest = CGRect(x: ol, y: 1 - ob, width: orr - ol, height: ob - ot)
            let zacatek = ProcessInfo.processInfo.systemUptime
            try? VNImageRequestHandler(cvPixelBuffer: pixelBuffer, options: [:]).perform([pozadavek])
            guard self.platne else { return }
            TitulkyCteni.zapsatRychlost((ProcessInfo.processInfo.systemUptime - zacatek) * 1000)
            TitulkyCteni.pridatPrecteny()
            // tip hry a telefon až po titulcích (titulky mají přednost – jako SideReads na Androidu)
            let hraTed = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            self.prectiRoh(pixelBuffer, sirka: sirka, vyska: vyska, hra: hraTed)
            self.prectiTip(pixelBuffer, sirka: sirka, vyska: vyska, hra: hraTed)
            self.prectiTelefon(pixelBuffer, sirka: sirka, vyska: vyska, hra: hraTed)
            self.sledovatTelefon(pixelBuffer)
            self.prectiUpozorneni(pixelBuffer, sirka: sirka, vyska: vyska, hra: hraTed)
        }
    }
}

/// Volba „Tipy hry“ pro každou hru zvlášť (UserDefaults „tipy@<hra>“), výchozí podle hry (u zapnuto, jako Android).
enum TipyNastaveni {
    static func zapnuto(hra: String) -> Bool { UserDefaults.standard.object(forKey: "tipy@" + hra) as? Bool ?? TipyVolba.shared.vychozi(hraId: hra) }
    static func nastavit(_ zapnuto: Bool, hra: String) { UserDefaults.standard.set(zapnuto, forKey: "tipy@" + hra) }
}

/// Volba „Překlad telefonu ve hře“ pro každou hru zvlášť (UserDefaults „telefon_preklad@<hra>“ jako na Androidu), výchozí podle hry.
enum TelefonNastaveni {
    static func zapnuto(hra: String) -> Bool { UserDefaults.standard.object(forKey: "telefon_preklad@" + hra) as? Bool ?? TelefonVolba.shared.vychozi(hraId: hra) }
    static func nastavit(_ zapnuto: Bool, hra: String) { UserDefaults.standard.set(zapnuto, forKey: "telefon_preklad@" + hra) }
    /// „Telefon jako ve hře“ – klíč telefon_tvar@<hra> jako na Androidu (GameOptions.PHONE_SHAPE), výchozí podle hry (GTA VI zapnuto).
    static func tvar(hra: String) -> Bool { UserDefaults.standard.object(forKey: "telefon_tvar@" + hra) as? Bool ?? TelefonVolba.shared.vychoziTvar(hraId: hra) }
    static func nastavitTvar(_ zapnuto: Bool, hra: String) { UserDefaults.standard.set(zapnuto, forKey: "telefon_tvar@" + hra) }

    /// Umístění (TelefonVolba.VEDLE / PRES / VOLNA) – klíče telefon_pres a telefon_volna jako Prefs.phoneOver / phoneFree na Androidu.
    static var umisteni: Int {
        get {
            let d = UserDefaults.standard
            return d.bool(forKey: "telefon_pres") ? Int(TelefonVolba.shared.PRES) : d.bool(forKey: "telefon_volna") ? Int(TelefonVolba.shared.VOLNA) : Int(TelefonVolba.shared.VEDLE)
        }
        set {
            UserDefaults.standard.set(newValue == Int(TelefonVolba.shared.PRES), forKey: "telefon_pres")
            UserDefaults.standard.set(newValue == Int(TelefonVolba.shared.VOLNA), forKey: "telefon_volna")
        }
    }
}

/// Volba „Menu vpravo dole“ pro každou hru zvlášť (UserDefaults „corner_menu@<hra>“ jako na Androidu): 0 vypnuto (výchozí),
/// 1 nad položkami, 2 přes položky.
enum RohNastaveni {
    static func rezim(hra: String) -> Int {
        guard !hra.isEmpty else { return 0 }
        return min(2, max(0, UserDefaults.standard.integer(forKey: RohVolba.shared.klic(hraId: hra))))
    }
    static func nastavit(_ rezim: Int, hra: String) { UserDefaults.standard.set(rezim, forKey: RohVolba.shared.klic(hraId: hra)) }
}

/// Volba „Překlad menu hry“ pro každou hru zvlášť (UserDefaults „game_menu@<hra>“ jako klíč na Androidu), výchozí podle hry.
enum MenuNastaveni {
    static func zapnuto(hra: String) -> Bool { UserDefaults.standard.object(forKey: "game_menu@" + hra) as? Bool ?? MenuVolba.shared.vychozi(hraId: hra) }
    static func nastavit(_ zapnuto: Bool, hra: String) { UserDefaults.standard.set(zapnuto, forKey: "game_menu@" + hra) }
}

/// Volba „Úkol pod titulky“ pro každou hru zvlášť (UserDefaults „ukol@<hra>“), výchozí zapnuto jako na Androidu.
enum UkolVolba {
    static func zapnuto(hra: String) -> Bool { UserDefaults.standard.object(forKey: "ukol@" + hra) as? Bool ?? true }
    static func nastavit(_ zapnuto: Bool, hra: String) { UserDefaults.standard.set(zapnuto, forKey: "ukol@" + hra) }

    /** Vzhled úkolu v TV (Titulky → Hra), výchozí jako nová instalace na Androidu: písmo 12, těsně pod úkolem, pozadí 40 %. */
    static var pismo: Int {
        get { UserDefaults.standard.object(forKey: "ukol_pismo") as? Int ?? Int(UkolVolby.shared.PISMO) }
        set { UserDefaults.standard.set(newValue, forKey: "ukol_pismo") }
    }
    static var poloha: Int {
        get { UserDefaults.standard.object(forKey: "ukol_poloha") as? Int ?? Int(UkolVolby.shared.POD) }
        set { UserDefaults.standard.set(newValue, forKey: "ukol_poloha") }
    }
    static var pozadi: Int {
        get { UserDefaults.standard.object(forKey: "ukol_pozadi") as? Int ?? Int(UkolVolby.shared.POZADI) }
        set { UserDefaults.standard.set(newValue, forKey: "ukol_pozadi") }
    }

    /// Barevná slova úkolu (jako Prefs.objColors na Androidu, od 30. 11. 2026 výchozí zapnuto; kdo vypnul, má vypnuto).
    static var barvy: Bool {
        get { UserDefaults.standard.object(forKey: "ukol_barvy") as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: "ukol_barvy") }
    }
}

/// Slova posledního nového úkolu a jejich barvy z obrazu (-1 = bílé) – TitulkyCteni zapíše, Ps5Model vezme po překladu.
enum UkolBarvy {
    private static let zamek = NSLock()
    private static var slova: [String] = []
    private static var barvy: [Int] = []

    static func nastav(_ s: [String], _ b: [Int]) { zamek.lock(); slova = s; barvy = b; zamek.unlock() }

    static func vezmi() -> (slova: [String], barvy: [Int]) {
        zamek.lock(); defer { zamek.unlock() }
        return (slova, barvy)
    }
}
