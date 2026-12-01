// Dekodér H.264 (díl 2, dokončení „dekódování videa“): snímky z vlastního spojení (RpSpojeni.swift) chodí v Annex B (start kódy
// 00 00 00 01), VideoToolbox chce AVCC (délka místo start kódu) a SPS/PPS zvlášť jako „format description“.
// Zatím bez zvuku a bez čtení titulků – to je díl 3, až tohle ověří uživatel na skutečné PS5.

import Foundation
import VideoToolbox

final class H264Decoder {
    private var session: VTDecompressionSession?
    private var popis: CMVideoFormatDescription?
    private var sps: [UInt8]?
    private var pps: [UInt8]?
    let onSnimek: (CVPixelBuffer) -> Void

    /// Počitadla pro hlášení (Poslat vývojáři): co přišlo a co VideoToolbox vrátil. Zámek – píše vlákno knihovny i VideoToolbox.
    struct Pocty {
        var snimku = 0, sps = 0, pps = 0, idr = 0, p = 0, jine = 0
        var relaci = 0, chybRelace = 0, chybDekodovani = 0, chybVystupu = 0
        var posledniChyba: OSStatus = 0
        /// Obraz z VideoToolboxu skutečně vyšel / dekodér se po chybách vyměnil / klíčový snímek se vyžádal od PS5.
        var vystupu = 0, obnov = 0, klicu = 0
        /// Chyby dekódování po sobě a zneplatněná relace (kVTInvalidSessionErr) – podle nich se dekodér vymění.
        var chybPoSobe = 0
        var neplatna = false
        /// Pro hlášení, proč obraz nevyšel: první chyba (poslední může být jen následek), výsledek vytvoření relace VT,
        /// profil a úroveň H.264 ze SPS, rozměr z popisu formátu a formát obrazu, který VT vydal (bez obsahu obrazu).
        var prvniChyba: OSStatus = 0
        var vytvoreni: OSStatus = 0
        var profil = ""
        var rozmer = ""
        var formatObrazu = ""
        var popis: String {
            "snímků \(snimku) · SPS \(sps) · PPS \(pps) · IDR \(idr) · P \(p) · jiné \(jine) · relací VT \(relaci)" +
            " · obrazů \(vystupu) · výměn dekodéru \(obnov) · klíčový snímek vyžádán \(klicu)×" +
            " · chyb relace \(chybRelace), dekódování \(chybDekodovani), výstupu \(chybVystupu)" +
            (posledniChyba != 0 ? " (poslední \(posledniChyba))" : "") +
            (prvniChyba != 0 && prvniChyba != posledniChyba ? " (první \(prvniChyba))" : "") +
            (vytvoreni != 0 ? " · vytvoření VT \(vytvoreni)" : "") +
            (profil.isEmpty ? "" : " · H.264 \(profil)") + (rozmer.isEmpty ? "" : " · \(rozmer)") +
            (formatObrazu.isEmpty ? "" : " · formát \(formatObrazu)")
        }
        mutating func chyba(_ s: OSStatus) {
            posledniChyba = s
            if prvniChyba == 0 { prvniChyba = s }
        }
    }
    private let zamek = NSLock()
    private var _pocty = Pocty()
    var pocty: Pocty { zamek.lock(); defer { zamek.unlock() }; return _pocty }
    private func zapocti(_ zmena: (inout Pocty) -> Void) { zamek.lock(); zmena(&_pocty); zamek.unlock() }

    /// Po výměně dekodéru se nedekóduje, dokud nepřijde klíčový snímek (nejvýš 5 s) – jako StreamReader.needKey na Androidu:
    /// nový dekodér by jinak dostával jen změny proti snímku, který nikdy neviděl, a obraz by nevyšel nikdy.
    /// Jen vlákno knihovny (zpracuj a žádost o klíčový snímek v Ps5Connection).
    private var cekaNaKlicOd: Date?
    private var posledniObnova = Date.distantPast
    /// Čeká se na klíčový snímek – Ps5Connection ho od PS5 vyžádá (nejvýš 1× za 1 s, jako Ps5Link.requestKey).
    var potrebujeKlic: Bool { cekaNaKlicOd != nil }
    func klicVyzadan() { zapocti { $0.klicu += 1 } }

    /// Návrat aplikace z pozadí (snímky mezi tím nešly do dekodéru, iOS mohl relaci zneplatnit): nová relace a čekat
    /// na klíčový snímek – Ps5Connection ho hned vyžádá. Jen vlákno knihovny (jako zpracuj).
    func poPozadi() {
        posledniObnova = Date()
        pripravSession()
        cekaNaKlicOd = Date()
        zapocti { $0.obnov += 1; $0.neplatna = false; $0.chybPoSobe = 0 }
    }
    /// Po tolika chybách dekódování po sobě (asi 1 s obrazu při 30 snímcích/s) se dekodér vymění.
    private static let chybNaVymenu = 30

    init(onSnimek: @escaping (CVPixelBuffer) -> Void) { self.onSnimek = onSnimek }

    /// Jeden snímek z knihovny (Annex B, může obsahovat víc NALU – SPS/PPS/slice za sebou). Vrací false, když
    /// snímek nejde dekódovat a má se vyžádat klíčový (stejně jako READ/DEC na Androidu).
    /// Všechny části obrazu (slice) jednoho snímku jdou do dekodéru najednou jako jeden vzorek – stejně jako na Androidu,
    /// kde MediaCodec dostane celý snímek. Po jednotlivých částech by VideoToolbox snímek s víc částmi nesložil.
    func zpracuj(_ buf: UnsafePointer<UInt8>, _ delka: Int) -> Bool {
        // PS5 posílá SPS/PPS s každým klíčovým snímkem – relace se přestaví jen při skutečné změně, jinak by
        // se zahazovala (a dekódování na chvíli stálo) při každém klíčovém snímku.
        var zmenaParametru = false
        let nalu = naluRozsahy(buf, delka)
        zapocti { p in
            p.snimku += 1
            for (typ, _) in nalu {
                switch typ {
                case 7: p.sps += 1
                case 8: p.pps += 1
                case 5: p.idr += 1
                case 1: p.p += 1
                default: p.jine += 1
                }
            }
        }
        var casti: [Range<Int>] = []
        var klicovy = false
        for (typ, rozsah) in nalu {
            switch typ {
            case 7, 8:
                let obsah = Array(UnsafeBufferPointer(start: buf + rozsah.lowerBound, count: rozsah.count))
                if typ == 7, obsah != sps { sps = obsah; zmenaParametru = true }
                if typ == 8, obsah != pps { pps = obsah; zmenaParametru = true }
            case 5, 1:
                casti.append(rozsah)
                if typ == 5 { klicovy = true }
            default: break
            }
        }
        if zmenaParametru {
            pripravSession()
        } else if sps != nil, pps != nil, Date().timeIntervalSince(posledniObnova) >= 1 {
            // dekodér nejde (iOS relaci zneplatnil, chyby po sobě, relace nevznikla): vyměnit a počkat na klíčový snímek
            let p = pocty
            if session == nil || p.neplatna || p.chybPoSobe >= Self.chybNaVymenu {
                posledniObnova = Date()
                pripravSession()
                cekaNaKlicOd = Date()
                zapocti { $0.obnov += 1; $0.neplatna = false; $0.chybPoSobe = 0 }
            }
        }
        guard !casti.isEmpty else { return session != nil }
        if let od = cekaNaKlicOd {
            if klicovy || Date().timeIntervalSince(od) > 5 { cekaNaKlicOd = nil } else { return true }
        }
        let poslano = dekodujSnimek(buf, casti)
        return poslano || session != nil
    }

    /// Rozdělí Annex B podle start kódů (3 nebo 4 bajty) na (typ NALU, rozsah obsahu bez start kódu).
    private func naluRozsahy(_ buf: UnsafePointer<UInt8>, _ delka: Int) -> [(Int, Range<Int>)] {
        var starty: [(pozice: Int, delkaKodu: Int)] = []
        var i = 0
        while i + 2 < delka {
            if buf[i] == 0, buf[i + 1] == 0 {
                if buf[i + 2] == 1 { starty.append((i, 3)); i += 3; continue }
                if i + 3 < delka, buf[i + 2] == 0, buf[i + 3] == 1 { starty.append((i, 4)); i += 4; continue }
            }
            i += 1
        }
        var vysledek: [(Int, Range<Int>)] = []
        for (idx, s) in starty.enumerated() {
            let zacatekObsahu = s.pozice + s.delkaKodu
            guard zacatekObsahu < delka else { continue }
            var konecObsahu = idx + 1 < starty.count ? starty[idx + 1].pozice : delka
            // nuly na konci (trailing_zero_8bits, výplň) k části nepatří – v AVCC by byly součástí délky části
            while konecObsahu > zacatekObsahu + 1, buf[konecObsahu - 1] == 0 { konecObsahu -= 1 }
            guard konecObsahu > zacatekObsahu else { continue }
            vysledek.append((Int(buf[zacatekObsahu] & 0x1F), zacatekObsahu..<konecObsahu))
        }
        return vysledek
    }

    private func pripravSession() {
        guard let sps, let pps else { return }
        var popis: CMVideoFormatDescription?
        let vysledek = sps.withUnsafeBufferPointer { s in
            pps.withUnsafeBufferPointer { p -> OSStatus in
                let ukazatele: [UnsafePointer<UInt8>] = [s.baseAddress!, p.baseAddress!]
                let delky: [Int] = [s.count, p.count]
                return CMVideoFormatDescriptionCreateFromH264ParameterSets(
                    allocator: kCFAllocatorDefault, parameterSetCount: 2, parameterSetPointers: ukazatele,
                    parameterSetSizes: delky, nalUnitHeaderLength: 4, formatDescriptionOut: &popis)
            }
        }
        guard vysledek == noErr, let popis else {
            zapocti { $0.chybRelace += 1; $0.chyba(vysledek) }
            return
        }
        // profil (66 Baseline, 77 Main, 100 High) a úroveň z hlavičky SPS, rozměr z popisu formátu – jen čísla
        let rozmery = CMVideoFormatDescriptionGetDimensions(popis)
        let profilSps = sps.count >= 4 ? "profil \(sps[1]) úroveň \(sps[3])" : ""
        zapocti { $0.profil = profilSps; $0.rozmer = "\(rozmery.width)×\(rozmery.height)" }
        self.popis = popis
        if let session { VTDecompressionSessionInvalidate(session) }
        // outputCallback: nil – každé dekódování si výsledek převezme rovnou přes outputHandler (níž).
        var novaSession: VTDecompressionSession?
        let vytvoreno = VTDecompressionSessionCreate(allocator: kCFAllocatorDefault, formatDescription: popis,
                                      decoderSpecification: nil, imageBufferAttributes: nil,
                                      outputCallback: nil, decompressionSessionOut: &novaSession)
        session = novaSession
        zapocti { p in
            p.vytvoreni = vytvoreno
            if novaSession != nil { p.relaci += 1 } else { p.chybRelace += 1; if vytvoreno != noErr { p.chyba(vytvoreno) } }
        }
    }

    /// [casti] ukazují na části obrazu (slice NALU typ 1 nebo 5) jednoho snímku v [buf]; vrací, jestli se dekódování
    /// vůbec zkusilo poslat. Bajty se do CMBlockBufferu kopírují hned (CMBlockBufferReplaceDataBytes), ať [buf] nemusí
    /// přežít déle než tohle volání – dekódování pak doběhne asynchronně na vlastní frontě VideoToolboxu.
    private func dekodujSnimek(_ buf: UnsafePointer<UInt8>, _ casti: [Range<Int>]) -> Bool {
        guard let session, let popis else { return false }
        let celkem = casti.reduce(0) { $0 + $1.count + 4 }
        var blok: CMBlockBuffer?
        let ok = CMBlockBufferCreateWithMemoryBlock(allocator: kCFAllocatorDefault, memoryBlock: nil,
                                                     blockLength: celkem, blockAllocator: kCFAllocatorDefault,
                                                     customBlockSource: nil, offsetToData: 0, dataLength: celkem,
                                                     flags: 0, blockBufferOut: &blok)
        guard ok == noErr, let blok else { return false }
        // AVCC: před každou částí její délka (4 bajty) místo start kódu
        var pozice = 0
        for rozsah in casti {
            let delka = rozsah.count
            let hlavickaOk = withUnsafeBytes(of: UInt32(delka).bigEndian) { hlavicka in
                CMBlockBufferReplaceDataBytes(with: hlavicka.baseAddress!, blockBuffer: blok, offsetIntoDestination: pozice, dataLength: 4)
            }
            let teloOk = CMBlockBufferReplaceDataBytes(with: buf + rozsah.lowerBound, blockBuffer: blok,
                                                        offsetIntoDestination: pozice + 4, dataLength: delka)
            guard hlavickaOk == noErr, teloOk == noErr else { return false }
            pozice += delka + 4
        }
        var vzorek: CMSampleBuffer?
        let ok2 = CMSampleBufferCreateReady(allocator: kCFAllocatorDefault, dataBuffer: blok,
                                             formatDescription: popis, sampleCount: 1, sampleTimingEntryCount: 0,
                                             sampleTimingArray: nil, sampleSizeEntryCount: 0, sampleSizeArray: nil,
                                             sampleBufferOut: &vzorek)
        guard ok2 == noErr, let vzorek else { return false }
        var vlajky = VTDecodeInfoFlags()
        // Novější jméno (bez „WithOutputHandler“), labely zůstaly stejné jako v C hlavičce.
        let stav = VTDecompressionSessionDecodeFrame(
            session, sampleBuffer: vzorek, flags: [], infoFlagsOut: &vlajky
        ) { [weak self] status, _, imageBuffer, _, _ in
            guard status == noErr, let imageBuffer else {
                self?.zapocti { p in
                    p.chybVystupu += 1
                    p.chybPoSobe += 1
                    if status != noErr { p.chyba(status) }
                    if status == kVTInvalidSessionErr { p.neplatna = true }
                }
                return
            }
            self?.zapocti { p in
                p.vystupu += 1; p.chybPoSobe = 0
                if p.formatObrazu.isEmpty { p.formatObrazu = H264Decoder.fourCC(CVPixelBufferGetPixelFormatType(imageBuffer)) }
            }
            self?.onSnimek(imageBuffer)
        }
        if stav != noErr {
            zapocti { p in
                p.chybDekodovani += 1
                p.chybPoSobe += 1
                p.chyba(stav)
                if stav == kVTInvalidSessionErr { p.neplatna = true }
            }
        }
        return stav == noErr
    }

    /// Formát obrazu jako čtyři znaky („420v“, „BGRA“) – do hlášení.
    private static func fourCC(_ t: OSType) -> String {
        let b = [UInt8((t >> 24) & 0xFF), UInt8((t >> 16) & 0xFF), UInt8((t >> 8) & 0xFF), UInt8(t & 0xFF)]
        return b.allSatisfy({ $0 >= 32 && $0 < 127 }) ? String(decoding: b, as: UTF8.self) : "\(t)"
    }

    deinit { if let session { VTDecompressionSessionInvalidate(session) } }
}
