// Dekodér H.264 (díl 2, dokončení „dekódování videa“): snímky z plchiaki.c chodí v Annex B (start kódy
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
        var popis: String {
            "snímků \(snimku) · SPS \(sps) · PPS \(pps) · IDR \(idr) · P \(p) · jiné \(jine) · relací VT \(relaci)" +
            " · chyb relace \(chybRelace), dekódování \(chybDekodovani), výstupu \(chybVystupu)" +
            (posledniChyba != 0 ? " (poslední \(posledniChyba))" : "")
        }
    }
    private let zamek = NSLock()
    private var _pocty = Pocty()
    var pocty: Pocty { zamek.lock(); defer { zamek.unlock() }; return _pocty }
    private func zapocti(_ zmena: (inout Pocty) -> Void) { zamek.lock(); zmena(&_pocty); zamek.unlock() }

    init(onSnimek: @escaping (CVPixelBuffer) -> Void) { self.onSnimek = onSnimek }

    /// Jeden snímek z knihovny (Annex B, může obsahovat víc NALU – SPS/PPS/slice za sebou). Vrací false, když
    /// snímek nejde dekódovat a má se vyžádat klíčový (stejně jako READ/DEC na Androidu).
    func zpracuj(_ buf: UnsafePointer<UInt8>, _ delka: Int) -> Bool {
        var povedloSeNeco = false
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
        for (typ, rozsah) in nalu {
            switch typ {
            case 7, 8:
                let obsah = Array(UnsafeBufferPointer(start: buf + rozsah.lowerBound, count: rozsah.count))
                if typ == 7, obsah != sps { sps = obsah; zmenaParametru = true }
                if typ == 8, obsah != pps { pps = obsah; zmenaParametru = true }
            case 5, 1:
                if zmenaParametru { pripravSession(); zmenaParametru = false }
                if dekodujSnimek(buf, rozsah) { povedloSeNeco = true }
            default: break
            }
        }
        if zmenaParametru { pripravSession() }
        return povedloSeNeco || session != nil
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
            let konecObsahu = idx + 1 < starty.count ? starty[idx + 1].pozice : delka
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
            zapocti { $0.chybRelace += 1; $0.posledniChyba = vysledek }
            return
        }
        self.popis = popis
        if let session { VTDecompressionSessionInvalidate(session) }
        // outputCallback: nil – každé dekódování si výsledek převezme rovnou přes outputHandler (níž).
        var novaSession: VTDecompressionSession?
        VTDecompressionSessionCreate(allocator: kCFAllocatorDefault, formatDescription: popis,
                                      decoderSpecification: nil, imageBufferAttributes: nil,
                                      outputCallback: nil, decompressionSessionOut: &novaSession)
        session = novaSession
        zapocti { p in
            if novaSession != nil { p.relaci += 1 } else { p.chybRelace += 1 }
        }
    }

    /// [rozsah] ukazuje na jeden slice NALU (typ 1 nebo 5) v [buf]; vrací, jestli se dekódování vůbec zkusilo poslat.
    /// Bajty se do CMBlockBufferu kopírují hned (CMBlockBufferReplaceDataBytes), ať [buf] nemusí přežít déle
    /// než tohle volání – dekódování pak doběhne asynchronně na vlastní frontě VideoToolboxu.
    private func dekodujSnimek(_ buf: UnsafePointer<UInt8>, _ rozsah: Range<Int>) -> Bool {
        guard let session, let popis else { return false }
        let delka = rozsah.count
        var blok: CMBlockBuffer?
        let ok = CMBlockBufferCreateWithMemoryBlock(allocator: kCFAllocatorDefault, memoryBlock: nil,
                                                     blockLength: delka + 4, blockAllocator: kCFAllocatorDefault,
                                                     customBlockSource: nil, offsetToData: 0, dataLength: delka + 4,
                                                     flags: 0, blockBufferOut: &blok)
        guard ok == noErr, let blok else { return false }
        let hlavickaOk = withUnsafeBytes(of: UInt32(delka).bigEndian) { hlavicka in
            CMBlockBufferReplaceDataBytes(with: hlavicka.baseAddress!, blockBuffer: blok, offsetIntoDestination: 0, dataLength: 4)
        }
        let teloOk = CMBlockBufferReplaceDataBytes(with: buf + rozsah.lowerBound, blockBuffer: blok,
                                                    offsetIntoDestination: 4, dataLength: delka)
        guard hlavickaOk == noErr, teloOk == noErr else { return false }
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
                self?.zapocti { $0.chybVystupu += 1; if status != noErr { $0.posledniChyba = status } }
                return
            }
            self?.onSnimek(imageBuffer)
        }
        if stav != noErr { zapocti { $0.chybDekodovani += 1; $0.posledniChyba = stav } }
        return stav == noErr
    }

    deinit { if let session { VTDecompressionSessionInvalidate(session) } }
}
