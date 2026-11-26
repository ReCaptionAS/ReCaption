// Záznam snímků po dávkách (jako SnapRecorder + core/SnapBatches na Androidu, 0.97.59): každé Start…Stop = dávka
// Documents/snimky/davka-<n>-<HHmmss>/ se snimek-0001.jpg… a index.txt (čas, důvod, události ze Zaznam od minulého snímku).
// Každých 250 ms mřížka jasu 64×36 z obrazu PS5; snímek se uloží jen při změně – nejvýš 1×/s, velká změna po klidu hned
// (pravidla SnapPacer). Barevně, nejvýš 960 px, JPEG 70 % (Android ukládá 1280 px a zmenšuje až při odeslání – tady rovnou,
// ať se dávka vejde do schránky bez přepočítávání). Stop po 10 min; všechny dávky nejvýš 300 MB (nejstarší se mažou).
// Vypnuté = za snímek jen jedna kontrola příznaku. Odeslání s hlášením v Poslat vývojáři (HlaseniModel).

import Foundation
import CoreImage
import ImageIO
import CoreVideo
import UIKit

final class ZaznamSnimku: ObservableObject, @unchecked Sendable {
    static let shared = ZaznamSnimku()

    static let maxMs: TimeInterval = 10 * 60
    static let kontrolaS: TimeInterval = 0.25
    static let intervalS: TimeInterval = 1.0
    static let rychleS: TimeInterval = 0.25
    static let klidS: TimeInterval = 0.6
    static let strop: Int64 = 300 * 1024 * 1024
    static let sirka: CGFloat = 960

    /// Zkratka na Domů (▶ ■ Snímky) – volba v Nastavení, výchozí vypnuto (jako snimky_domu na Androidu).
    static var naDomu: Bool {
        get { UserDefaults.standard.bool(forKey: "snimky_domu") }
        set { UserDefaults.standard.set(newValue, forKey: "snimky_domu") }
    }

    @Published private(set) var nahrava = false
    @Published private(set) var pocet = 0
    /// Hotové dávky (nejnovější první) – pro Poslat vývojáři.
    @Published private(set) var davky: [URL] = []

    private let fronta = DispatchQueue(label: "cz.recaption.snimky", qos: .utility)
    private let zamek = NSLock()
    private var bezi = false
    private var posledniKontrola = Date.distantPast
    private var pracuje = false

    // stav dávky (jen na frontě)
    private var slozka: URL?
    private var cislo = 0
    private var zacatek = Date()
    private var index = 0
    private var znacka = 0
    private var predchozi: [Int]?
    private var ulozeny: [Int]?
    private var posledniUlozeni = Date.distantPast
    private var klidOd = Date.distantPast
    private var konecCasovac: DispatchWorkItem?
    private let ci = CIContext(options: [.useSoftwareRenderer: false])

    private init() { obnovitSeznam() }

    static var koren: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("snimky", isDirectory: true)
    }

    func prepnout() { if nahrava { stop() } else { start() } }

    func start() {
        guard !nahrava else { return }
        nahrava = true
        pocet = 0
        fronta.async { [self] in
            let fm = FileManager.default
            try? fm.createDirectory(at: Self.koren, withIntermediateDirectories: true)
            cislo = Self.dalsiCislo()
            let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "HHmmss"
            zacatek = Date()
            let s = Self.koren.appendingPathComponent("davka-\(cislo)-\(f.string(from: zacatek))", isDirectory: true)
            try? fm.createDirectory(at: s, withIntermediateDirectories: true)
            slozka = s
            index = 0
            predchozi = nil; ulozeny = nil
            posledniUlozeni = .distantPast; klidOd = .distantPast
            znacka = Zaznam.celkem
            let i = Bundle.main.infoDictionary
            let hlavicka = "ReCaption – dávka snímků \(cislo), začátek \(Self.cas(zacatek))\n" +
                "iPhone \(UIDevice.current.systemVersion), ReCaption \(i?["CFBundleShortVersionString"] as? String ?? "?") (\(i?["CFBundleVersion"] as? String ?? "0"))\n" +
                "Formát: #číslo čas +sekundy od začátku soubor šířka×výška důvod (prvni/zmena/velka); pod tím co aplikace od minulého snímku zapsala.\n\n"
            try? hlavicka.data(using: .utf8)?.write(to: s.appendingPathComponent("index.txt"))
            Self.uklid(nechat: s)
            zamek.lock(); bezi = true; zamek.unlock()
            Zaznam.pis("SNAP|start dávka \(cislo)")
            let konec = DispatchWorkItem { [weak self] in DispatchQueue.main.async { self?.stop() } }
            konecCasovac = konec
            fronta.asyncAfter(deadline: .now() + Self.maxMs, execute: konec)
        }
    }

    func stop() {
        guard nahrava else { return }
        nahrava = false
        zamek.lock(); bezi = false; zamek.unlock()
        fronta.async { [self] in
            konecCasovac?.cancel(); konecCasovac = nil
            let n = index
            if n == 0, let s = slozka { try? FileManager.default.removeItem(at: s) }
            slozka = nil
            Zaznam.pis("SNAP|stop \(n) snímků")
            obnovitSeznam()
        }
    }

    /// Nový obraz z PS5 (vlákno dekodéru). Vypnuté = jen kontrola příznaku; jinak nejvýš 1× za 250 ms na frontu.
    func nabidni(_ pb: CVPixelBuffer) {
        zamek.lock()
        let ted = Date()
        guard bezi, !pracuje, ted.timeIntervalSince(posledniKontrola) >= Self.kontrolaS else { zamek.unlock(); return }
        posledniKontrola = ted
        pracuje = true
        zamek.unlock()
        fronta.async { [self] in
            defer { zamek.lock(); pracuje = false; zamek.unlock() }
            guard slozka != nil, let m = Self.mrizka(pb), let duvod = rozhodnout(m, ted) else { return }
            ulozit(pb, duvod: duvod, cas: ted)
        }
    }

    /// Pravidla SnapPacer (core/SnapBatches.kt): "prvni" / "zmena" / "velka", nil = neukládat.
    private func rozhodnout(_ m: [Int], _ ted: Date) -> String? {
        let protiPredchozimu = Self.rozdil(predchozi, m)
        let klid = predchozi != nil && ted.timeIntervalSince(klidOd) >= Self.klidS
        if protiPredchozimu != 0 { klidOd = ted }
        predchozi = m
        let prvni = ulozeny == nil
        let protiUlozenemu = Self.rozdil(ulozeny, m)
        let od = ted.timeIntervalSince(posledniUlozeni)
        let ulozit: Bool
        switch protiUlozenemu {
        case 0: ulozit = false
        case 1: ulozit = od >= Self.intervalS
        default: ulozit = od >= Self.intervalS || (klid && od >= Self.rychleS)
        }
        guard ulozit else { return nil }
        ulozeny = m
        posledniUlozeni = ted
        return prvni ? "prvni" : (protiUlozenemu == 2 ? "velka" : "zmena")
    }

    private func ulozit(_ pb: CVPixelBuffer, duvod: String, cas: Date) {
        guard let s = slozka else { return }
        var obraz = CIImage(cvPixelBuffer: pb)
        let w = obraz.extent.width
        if w > Self.sirka { obraz = obraz.transformed(by: CGAffineTransform(scaleX: Self.sirka / w, y: Self.sirka / w)) }
        let volby = [CIImageRepresentationOption(rawValue: kCGImageDestinationLossyCompressionQuality as String): 0.7]
        guard let jpeg = ci.jpegRepresentation(of: obraz, colorSpace: CGColorSpaceCreateDeviceRGB(), options: volby) else { return }
        index += 1
        let jmeno = "snimek-" + String(format: "%04d", index) + ".jpg"
        try? jpeg.write(to: s.appendingPathComponent(jmeno))
        let udalosti = Zaznam.od(znacka)
        znacka = Zaznam.celkem
        var radek = "#" + String(format: "%04d", index) + " " + Self.cas(cas) + " +" +
            String(format: "%.1f", cas.timeIntervalSince(zacatek)) + "s " + jmeno + " " +
            "\(Int(obraz.extent.width))×\(Int(obraz.extent.height)) " + duvod + "\n"
        for u in udalosti.suffix(40) { radek += "  " + String(u.prefix(300)) + "\n" }
        if let h = try? FileHandle(forWritingTo: s.appendingPathComponent("index.txt")) {
            h.seekToEndOfFile(); h.write(Data(radek.utf8)); try? h.close()
        }
        let n = index
        DispatchQueue.main.async { [weak self] in self?.pocet = n }
    }

    /// Mřížka jasu 64×36 (jako SnapBatches.thumb): u obrazu s rovinami jas z první, jinak zelená složka BGRA.
    private static func mrizka(_ pb: CVPixelBuffer) -> [Int]? {
        let tw = 64, th = 36
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
        let rovinne = CVPixelBufferIsPlanar(pb)
        let w = rovinne ? CVPixelBufferGetWidthOfPlane(pb, 0) : CVPixelBufferGetWidth(pb)
        let h = rovinne ? CVPixelBufferGetHeightOfPlane(pb, 0) : CVPixelBufferGetHeight(pb)
        let radek = rovinne ? CVPixelBufferGetBytesPerRowOfPlane(pb, 0) : CVPixelBufferGetBytesPerRow(pb)
        guard w >= tw, h >= th, let zaklad = rovinne ? CVPixelBufferGetBaseAddressOfPlane(pb, 0) : CVPixelBufferGetBaseAddress(pb) else { return nil }
        let b = zaklad.assumingMemoryBound(to: UInt8.self)
        let krok = rovinne ? 1 : 4
        let posun = rovinne ? 0 : 1
        var out = [Int](repeating: 0, count: tw * th)
        for cy in 0..<th {
            for cx in 0..<tw {
                let x0 = cx * w / tw, x1 = (cx + 1) * w / tw
                let y0 = cy * h / th, y1 = (cy + 1) * h / th
                let sx = max(1, (x1 - x0) / 8), sy = max(1, (y1 - y0) / 8)
                var soucet = 0, n = 0
                var yy = y0
                while yy < y1 {
                    var xx = x0
                    while xx < x1 { soucet += Int(b[yy * radek + xx * krok + posun]); n += 1; xx += sx }
                    yy += sy
                }
                out[cy * tw + cx] = n > 0 ? soucet / n : 0
            }
        }
        return out
    }

    /// 0 = beze změny, 1 = drobná (buňka o 6+), 2 = velká (8 % buněk o 20+) – SnapBatches.diff.
    private static func rozdil(_ a: [Int]?, _ b: [Int]) -> Int {
        guard let a, a.count == b.count else { return 2 }
        var nejaka = false
        var velkych = 0
        for i in 0..<a.count {
            let d = abs(a[i] - b[i])
            if d >= 6 { nejaka = true }
            if d >= 20 { velkych += 1 }
        }
        return velkych * 100 >= a.count * 8 ? 2 : (nejaka ? 1 : 0)
    }

    private static func cas(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "HH:mm:ss.SSS"
        return f.string(from: d)
    }

    private static func cisloDavky(_ u: URL) -> Int? {
        let d = u.lastPathComponent.split(separator: "-")
        guard d.count == 3, d[0] == "davka" else { return nil }
        return Int(d[1])
    }

    private static func vsechny() -> [URL] {
        ((try? FileManager.default.contentsOfDirectory(at: koren, includingPropertiesForKeys: nil)) ?? [])
            .filter { cisloDavky($0) != nil }
            .sorted { (cisloDavky($0) ?? 0) > (cisloDavky($1) ?? 0) }
    }

    private static func dalsiCislo() -> Int { (vsechny().compactMap(cisloDavky).max() ?? 0) + 1 }

    static func velikost(_ slozka: URL) -> Int64 {
        let soubory = (try? FileManager.default.contentsOfDirectory(at: slozka, includingPropertiesForKeys: [.fileSizeKey])) ?? []
        return soubory.reduce(0) { $0 + Int64((try? $1.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0) }
    }

    /// Všechny dávky nejvýš 300 MB – mažou se nejstarší, nahrávaná nikdy.
    private static func uklid(nechat: URL) {
        var soucet: Int64 = 0
        for d in vsechny() {
            soucet += velikost(d)
            if soucet > strop, d != nechat { try? FileManager.default.removeItem(at: d) }
        }
    }

    private func obnovitSeznam() {
        let nahravana = slozka
        let hotove = Self.vsechny().filter { $0 != nahravana }
        DispatchQueue.main.async { [weak self] in self?.davky = hotove }
    }

    /// Dávka smazaná po úspěšném odeslání (jako snd_deleted na Androidu).
    func smazat(_ davka: URL) {
        fronta.async { [self] in
            try? FileManager.default.removeItem(at: davka)
            obnovitSeznam()
        }
    }

    /// Soubory dávky do ZIPu (snimky/…): index.txt celý, snímků tolik, aby se vešly do [limit] bajtů (každý n-tý).
    static func doZipu(_ davka: URL, limit: Int64) -> [(String, Data)] {
        let fm = FileManager.default
        let soubory = ((try? fm.contentsOfDirectory(at: davka, includingPropertiesForKeys: [.fileSizeKey])) ?? [])
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
        var out: [(String, Data)] = []
        if let i = try? Data(contentsOf: davka.appendingPathComponent("index.txt")) { out.append(("snimky/index.txt", i)) }
        let jpg = soubory.filter { $0.pathExtension == "jpg" }
        let celkem = jpg.reduce(Int64(0)) { $0 + Int64((try? $1.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0) }
        let n = max(1, Int((celkem + limit - 1) / max(limit, 1)))
        for (i, u) in jpg.enumerated() where i % n == 0 {
            if let d = try? Data(contentsOf: u) { out.append(("snimky/" + u.lastPathComponent, d)) }
        }
        return out
    }
}

/// ZIP bez komprese (JPEG se už nezmenší) – stejný tvar jako zipBajty v Hlaseni.kt.
enum ZipBezKomprese {
    private static let tabulka: [UInt32] = (0..<256).map { n -> UInt32 in
        var c = UInt32(n)
        for _ in 0..<8 { c = (c & 1) != 0 ? 0xEDB88320 ^ (c >> 1) : c >> 1 }
        return c
    }

    static func crc32(_ d: Data) -> UInt32 {
        var c: UInt32 = 0xFFFFFFFF
        for b in d { c = tabulka[Int((c ^ UInt32(b)) & 0xFF)] ^ (c >> 8) }
        return c ^ 0xFFFFFFFF
    }

    static func zip(_ soubory: [(String, Data)]) -> Data {
        var out = Data()
        var adresar = Data()
        func u16(_ d: inout Data, _ v: Int) { d.append(UInt8(v & 0xFF)); d.append(UInt8((v >> 8) & 0xFF)) }
        func u32(_ d: inout Data, _ v: UInt32) { for i in 0..<4 { d.append(UInt8((v >> (8 * UInt32(i))) & 0xFF)) } }
        for (jmeno, data) in soubory {
            let j = Data(jmeno.utf8)
            let crc = crc32(data)
            let offset = UInt32(out.count)
            u32(&out, 0x04034b50); u16(&out, 20); u16(&out, 0x0800); u16(&out, 0); u16(&out, 0); u16(&out, 0x21)
            u32(&out, crc); u32(&out, UInt32(data.count)); u32(&out, UInt32(data.count)); u16(&out, j.count); u16(&out, 0)
            out.append(j); out.append(data)
            u32(&adresar, 0x02014b50); u16(&adresar, 20); u16(&adresar, 20); u16(&adresar, 0x0800); u16(&adresar, 0)
            u16(&adresar, 0); u16(&adresar, 0x21); u32(&adresar, crc); u32(&adresar, UInt32(data.count)); u32(&adresar, UInt32(data.count))
            u16(&adresar, j.count); u16(&adresar, 0); u16(&adresar, 0); u16(&adresar, 0); u16(&adresar, 0); u32(&adresar, 0)
            u32(&adresar, offset); adresar.append(j)
        }
        let zacatekAdresare = UInt32(out.count)
        out.append(adresar)
        u32(&out, 0x06054b50); u16(&out, 0); u16(&out, 0); u16(&out, soubory.count); u16(&out, soubory.count)
        u32(&out, UInt32(adresar.count)); u32(&out, zacatekAdresare); u16(&out, 0)
        return out
    }
}
