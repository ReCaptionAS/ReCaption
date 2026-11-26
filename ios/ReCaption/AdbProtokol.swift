// Ladění po síti (ADB přes TCP, port 5555) z iPhonu – to, co na Androidu dělá knihovna dadb: rámce zpráv ADB, přihlášení
// klíčem RSA (podpis tokenu z TV, poprvé veřejný klíč a „Povolit ladění?“ v TV), příkazy shell: a exec: (instalace
// s daty na vstupu). Jen klient, jen jeden proud najednou – víc nahrání do Android TV nepotřebuje.
// Bezdrátové ladění s párovacím kódem (Android 11+, TLS) neumí, stejně jako Android (TV pak pošle STLS → chyba „wireless“).
// Klíč: RSA 2048 v Keychain (jen v tomto zařízení), veřejný ve tvaru adbkey.pub počítá společná logika (AtvTv.verejnyKlic).
// Používá AtvNahrani.swift. Testy: ReCaptionTests/AdbProtokolTests.swift.

import Foundation
import Network
import Security
import Jadro

// MARK: zprávy

/// Příkazy ADB (4 písmena ASCII jako číslo, little-endian).
enum AdbPrikaz {
    static let cnxn: UInt32 = 0x4e58_4e43
    static let auth: UInt32 = 0x4854_5541
    static let open: UInt32 = 0x4e45_504f
    static let okay: UInt32 = 0x5941_4b4f
    static let clse: UInt32 = 0x4553_4c43
    static let wrte: UInt32 = 0x4554_5257
    static let stls: UInt32 = 0x534c_5453

    /// Druhy zprávy AUTH (arg0).
    static let authToken: UInt32 = 1
    static let authPodpis: UInt32 = 2
    static let authKlic: UInt32 = 3
}

/// Jedna zpráva ADB: hlavička 24 bajtů (příkaz, arg0, arg1, délka dat, součet bajtů dat, příkaz XOR 0xffffffff) + data.
struct AdbZprava: Equatable {
    var prikaz: UInt32
    var arg0: UInt32
    var arg1: UInt32
    var data: Data = Data()

    static let delkaHlavicky = 24
    /// Verze protokolu: od 0x01000001 se součet dat nekontroluje (posíláme ho přesto, ať projdou i starší TV).
    static let verze: UInt32 = 0x0100_0001
    /// Kolik dat v jedné zprávě umíme přijmout.
    static let nejvicDat: UInt32 = 1024 * 1024

    /// Součet bajtů dat (kontrolní součet starších verzí ADB).
    static func soucet(_ d: Data) -> UInt32 {
        var s: UInt32 = 0
        for b in d { s &+= UInt32(b) }
        return s
    }

    func bajty() -> Data {
        var d = Data(capacity: Self.delkaHlavicky + data.count)
        for v in [prikaz, arg0, arg1, UInt32(data.count), Self.soucet(data), prikaz ^ 0xffff_ffff] {
            withUnsafeBytes(of: v.littleEndian) { d.append(contentsOf: $0) }
        }
        d.append(data)
        return d
    }

    /// Hlavička z 24 bajtů → (zpráva bez dat, délka dat, součet); nil = nejde o ADB (špatná kontrola příkazu) nebo moc dat.
    static func hlavicka(_ d: Data) -> (zprava: AdbZprava, delka: Int, soucet: UInt32)? {
        guard d.count == delkaHlavicky else { return nil }
        let b = [UInt8](d)
        func u32(_ i: Int) -> UInt32 {
            UInt32(b[i]) | UInt32(b[i + 1]) << 8 | UInt32(b[i + 2]) << 16 | UInt32(b[i + 3]) << 24
        }
        let prikaz = u32(0), delka = u32(12), magic = u32(20)
        guard magic == prikaz ^ 0xffff_ffff, delka <= nejvicDat else { return nil }
        return (AdbZprava(prikaz: prikaz, arg0: u32(4), arg1: u32(8)), Int(delka), u32(16))
    }

    /// Text dat bez koncové nuly (banner, výstup příkazu).
    var text: String {
        var d = data
        while d.last == 0 { d.removeLast() }
        return String(decoding: d, as: UTF8.self)
    }

    /// Data jako text ukončený nulou (OPEN, CNXN, veřejný klíč).
    static func sNulou(_ s: String) -> Data {
        var d = Data(s.utf8)
        d.append(0)
        return d
    }
}

/// Proč spojení ADB skončilo (AtvNahrani.swift z toho udělá kód pro hráče).
enum AdbChyba: Error, Equatable {
    /// Spojení se nepovedlo navázat (port zavřený, TV nedostupná).
    case spojeni
    /// TV spojení zavřela.
    case uzavreno
    /// TV v čas neodpověděla.
    case casVyprsel
    /// Na portu je něco jiného než ADB.
    case neniAdb
    /// TV chce šifrované spojení (Bezdrátové ladění s párovacím kódem) – to neumíme.
    case tls
    /// TV klíč nepřijala (podruhé chtěla nový token i po poslání veřejného klíče).
    case odmitnuto
    /// TV odmítla otevřít proud (shell / exec).
    case proudOdmitnut
    /// Výstup příkazu je nesmyslně velký.
    case mocDat
    /// Klíč v Keychain nejde vytvořit ani načíst.
    case klic
}

// MARK: klíč

enum AdbKlic {
    private static let tag = Data("cz.recaption.atv.adb".utf8)
    /// Jméno za klíčem v adbkey.pub (TV ho ukáže v seznamu povolených počítačů).
    static let jmeno = "ReCaption@iPhone"

    /// Soukromý klíč RSA 2048 z Keychain; když tam není, vytvoří se (jen v tomto zařízení, neopouští ho).
    static func nacti() throws -> SecKey {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassKey,
                                     kSecAttrApplicationTag as String: tag,
                                     kSecAttrKeyType as String: kSecAttrKeyTypeRSA,
                                     kSecReturnRef as String: true]
        var vysledek: CFTypeRef?
        if SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess, let v = vysledek,
           CFGetTypeID(v) == SecKeyGetTypeID() {
            return v as! SecKey
        }
        let atributy: [String: Any] = [
            kSecAttrKeyType as String: kSecAttrKeyTypeRSA,
            kSecAttrKeySizeInBits as String: 2048,
            kSecPrivateKeyAttrs as String: [
                kSecAttrIsPermanent as String: true,
                kSecAttrApplicationTag as String: tag,
                kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            ] as [String: Any],
        ]
        var chyba: Unmanaged<CFError>?
        guard let k = SecKeyCreateRandomKey(atributy as CFDictionary, &chyba) else { throw AdbChyba.klic }
        return k
    }

    /// Podpis tokenu z TV: adbd ověřuje RSA PKCS#1 v1.5 s SHA-1, přičemž token (20 bajtů) bere jako hotový otisk.
    static func podepis(_ token: Data, klicem k: SecKey) throws -> Data {
        var chyba: Unmanaged<CFError>?
        guard let s = SecKeyCreateSignature(k, .rsaSignatureDigestPKCS1v15SHA1, token as CFData, &chyba) as Data? else {
            throw AdbChyba.klic
        }
        return s
    }

    /// Veřejný klíč ve tvaru adbkey.pub (bez koncové nuly); "" = nejde.
    static func verejny(_ soukromy: SecKey) -> String {
        guard let pub = SecKeyCopyPublicKey(soukromy),
              let der = SecKeyCopyExternalRepresentation(pub, nil) as Data? else { return "" }
        return adbkey(der: der)
    }

    /// Veřejný klíč RSA v DER (PKCS#1, jak ho vydá Keychain) → adbkey.pub; "" = nejde.
    static func adbkey(der: Data, jmeno: String = AdbKlic.jmeno) -> String {
        guard let rsa = rsaVerejny(der: der), rsa.exponent <= UInt64(Int64.max) else { return "" }
        let hex = rsa.modul.map { String(format: "%02x", $0) }.joined()
        return AtvTv.shared.verejnyKlic(modulHex: hex, exponent: Int64(rsa.exponent), jmeno: jmeno)
    }

    /// RSAPublicKey (PKCS#1, DER: SEQUENCE { INTEGER n, INTEGER e }) → modul bez úvodních nul a exponent.
    static func rsaVerejny(der: Data) -> (modul: Data, exponent: UInt64)? {
        let b = [UInt8](der)
        var i = 0
        func delka() -> Int? {
            guard i < b.count else { return nil }
            let prvni = Int(b[i]); i += 1
            if prvni < 0x80 { return prvni }
            let pocet = prvni & 0x7f
            guard pocet >= 1, pocet <= 3, i + pocet <= b.count else { return nil }
            var n = 0
            for _ in 0..<pocet { n = n << 8 | Int(b[i]); i += 1 }
            return n
        }
        func cislo() -> [UInt8]? {
            guard i < b.count, b[i] == 0x02 else { return nil }
            i += 1
            guard let n = delka(), n > 0, i + n <= b.count else { return nil }
            var v = Array(b[i..<i + n]); i += n
            while v.count > 1, v.first == 0 { v.removeFirst() }
            return v
        }
        guard b.first == 0x30 else { return nil }
        i = 1
        guard let celkem = delka(), i + celkem <= b.count, let n = cislo(), let e = cislo(), e.count <= 8 else { return nil }
        let exponent = e.reduce(UInt64(0)) { $0 << 8 | UInt64($1) }
        return (Data(n), exponent)
    }
}

// MARK: přenos

/// Přenos bajtů – TCP do TV (AdbTcp), v testech předstíraná TV.
protocol AdbKanal: AnyObject {
    func posli(_ d: Data) async throws
    /// Přesně [n] bajtů, nejdéle [limit] sekund.
    func prijmi(_ n: Int, limit: TimeInterval) async throws -> Data
    func zavri()
}

/// Jednorázové dokončení pokračování (odpověď, chyba nebo vypršení – co přijde první).
private final class AdbJednou<T>: @unchecked Sendable {
    private let zamek = NSLock()
    private var c: CheckedContinuation<T, Error>?
    init(_ c: CheckedContinuation<T, Error>) { self.c = c }
    /// true = dokončilo právě toto volání.
    @discardableResult
    func hotovo(_ r: Result<T, Error>) -> Bool {
        zamek.lock(); let k = c; c = nil; zamek.unlock()
        k?.resume(with: r)
        return k != nil
    }
}

/// TCP spojení s TV přes Network (bez ATS – jen domácí síť).
final class AdbTcp: AdbKanal, @unchecked Sendable {
    private let spojeni: NWConnection
    private let fronta = DispatchQueue(label: "cz.recaption.adb")

    init(ip: String, port: Int) {
        let p = NWEndpoint.Port(rawValue: UInt16(clamping: port)) ?? 5555
        let tcp = NWProtocolTCP.Options()
        tcp.noDelay = true
        tcp.connectionTimeout = 5
        spojeni = NWConnection(host: NWEndpoint.Host(ip), port: p, using: NWParameters(tls: nil, tcp: tcp))
    }

    func otevri(limit: TimeInterval) async throws {
        try await withCheckedThrowingContinuation { (c: CheckedContinuation<Void, Error>) in
            let j = AdbJednou(c)
            spojeni.stateUpdateHandler = { stav in
                switch stav {
                case .ready: j.hotovo(.success(()))
                case .failed, .cancelled, .waiting: j.hotovo(.failure(AdbChyba.spojeni))
                default: break
                }
            }
            spojeni.start(queue: fronta)
            fronta.asyncAfter(deadline: .now() + limit) { j.hotovo(.failure(AdbChyba.spojeni)) }
        }
        spojeni.stateUpdateHandler = nil
    }

    func posli(_ d: Data) async throws {
        try await withCheckedThrowingContinuation { (c: CheckedContinuation<Void, Error>) in
            spojeni.send(content: d, completion: .contentProcessed { e in
                if e != nil { c.resume(throwing: AdbChyba.uzavreno) } else { c.resume() }
            })
        }
    }

    func prijmi(_ n: Int, limit: TimeInterval) async throws -> Data {
        if n == 0 { return Data() }
        return try await withCheckedThrowingContinuation { (c: CheckedContinuation<Data, Error>) in
            let j = AdbJednou(c)
            spojeni.receive(minimumIncompleteLength: n, maximumLength: n) { data, _, konec, chyba in
                if let data, data.count == n { j.hotovo(.success(data)); return }
                j.hotovo(.failure(chyba == nil && !konec ? AdbChyba.spojeni : AdbChyba.uzavreno))
            }
            fronta.asyncAfter(deadline: .now() + limit) { [spojeni] in
                // po vypršení je spojení k ničemu (rozečtená zpráva) – zavřít
                if j.hotovo(.failure(AdbChyba.casVyprsel)) { spojeni.cancel() }
            }
        }
    }

    func zavri() { spojeni.cancel() }

    /// Port na adrese přijímá spojení (pomocník krok za krokem, hledání TV v síti).
    static func otevreno(_ ip: String, _ port: Int, limit: TimeInterval = 1) async -> Bool {
        let t = AdbTcp(ip: ip, port: port)
        defer { t.zavri() }
        do { try await t.otevri(limit: limit); return true } catch { return false }
    }
}

// MARK: klient

/// Klient ADB nad [kanal]. Volat postupně z jedné úlohy (ne souběžně).
final class AdbKlient {
    private let kanal: AdbKanal
    /// Kolik dat TV přijme v jedné zprávě (z jejího CNXN).
    private(set) var maxData = 4096
    private(set) var banner = ""
    private var dalsiId: UInt32 = 1
    /// Limit pro běžnou odpověď TV (sekundy).
    var limit: TimeInterval = 10
    /// Nejdelší čekání na hráče („Povolit ladění?“) a ticho při instalaci.
    var cekani: TimeInterval = 120

    init(kanal: AdbKanal) { self.kanal = kanal }

    func posli(_ z: AdbZprava) async throws { try await kanal.posli(z.bajty()) }

    func prijmi(limit: TimeInterval) async throws -> AdbZprava {
        let h = try await kanal.prijmi(AdbZprava.delkaHlavicky, limit: limit)
        guard let hh = AdbZprava.hlavicka(h) else { throw AdbChyba.neniAdb }
        var zprava = hh.zprava
        zprava.data = try await kanal.prijmi(hh.delka, limit: limit)
        return zprava
    }

    /// Spojení a přihlášení: podpis tokenu klíčem; neznámý klíč = poslat veřejný ([potvrzeni] – TV se ptá hráče).
    func pripojit(klic: SecKey, verejny: String, potvrzeni: () -> Void) async throws {
        try await posli(AdbZprava(prikaz: AdbPrikaz.cnxn, arg0: AdbZprava.verze, arg1: AdbZprava.nejvicDat,
                                  data: AdbZprava.sNulou("host::")))
        var podepsano = false
        var klicPoslan = false
        while true {
            let z = try await prijmi(limit: klicPoslan ? cekani : limit)
            switch z.prikaz {
            case AdbPrikaz.cnxn:
                maxData = Int(min(max(z.arg1, 1024), AdbZprava.nejvicDat))
                banner = z.text
                return
            case AdbPrikaz.stls:
                throw AdbChyba.tls
            case AdbPrikaz.auth where z.arg0 == AdbPrikaz.authToken:
                if !podepsano {
                    podepsano = true
                    let podpis = try AdbKlic.podepis(z.data, klicem: klic)
                    try await posli(AdbZprava(prikaz: AdbPrikaz.auth, arg0: AdbPrikaz.authPodpis, arg1: 0, data: podpis))
                } else if !klicPoslan {
                    // TV tento klíč nezná – pošle se veřejný a TV se zeptá „Povolit ladění?“
                    guard !verejny.isEmpty else { throw AdbChyba.klic }
                    klicPoslan = true
                    try await posli(AdbZprava(prikaz: AdbPrikaz.auth, arg0: AdbPrikaz.authKlic, arg1: 0,
                                              data: AdbZprava.sNulou(verejny)))
                    potvrzeni()
                } else {
                    throw AdbChyba.odmitnuto
                }
            default:
                continue
            }
        }
    }

    /// Příkaz v TV (shell:) → celý výstup.
    func shell(_ prikaz: String) async throws -> String {
        try await proud("shell:" + prikaz, vstup: nil, prubeh: nil)
    }

    /// Příkaz v TV s daty na vstupu (exec:, např. `cmd package install -S <velikost>`) → výstup.
    func exec(_ prikaz: String, vstup: AdbVstup, prubeh: ((Double) -> Void)?) async throws -> String {
        try await proud("exec:" + prikaz, vstup: vstup, prubeh: prubeh)
    }

    private func proud(_ sluzba: String, vstup: AdbVstup?, prubeh: ((Double) -> Void)?) async throws -> String {
        let id = dalsiId
        dalsiId &+= 1
        if dalsiId == 0 { dalsiId = 1 }
        try await posli(AdbZprava(prikaz: AdbPrikaz.open, arg0: id, arg1: 0, data: AdbZprava.sNulou(sluzba)))
        var vystup = Data()
        var vzdalene: UInt32 = 0
        var zavreno = false

        /// Jedna zpráva pro náš proud; WRTE se potvrdí a přidá k výstupu. Vrací true, když přišlo OKAY.
        func zpracuj(_ z: AdbZprava) async throws -> Bool {
            guard z.arg1 == id else { return false }
            switch z.prikaz {
            case AdbPrikaz.okay:
                if vzdalene == 0 { vzdalene = z.arg0 }
                return true
            case AdbPrikaz.wrte:
                if vzdalene == 0 { vzdalene = z.arg0 }
                vystup.append(z.data)
                if vystup.count > 4 * 1024 * 1024 { throw AdbChyba.mocDat }
                try await posli(AdbZprava(prikaz: AdbPrikaz.okay, arg0: id, arg1: vzdalene))
            case AdbPrikaz.clse:
                if vzdalene == 0 { throw AdbChyba.proudOdmitnut }
                zavreno = true
            default:
                break
            }
            return false
        }

        // otevření: čekat na OKAY s číslem proudu v TV
        while !zavreno {
            if try await zpracuj(try await prijmi(limit: limit)), vzdalene != 0 { break }
        }

        if let vstup, !zavreno {
            let celkem = max(vstup.velikost, 1)
            var poslano = 0
            var naposled = -1
            while !zavreno, let kus = try vstup.dalsi(maxData) {
                try await posli(AdbZprava(prikaz: AdbPrikaz.wrte, arg0: id, arg1: vzdalene, data: kus))
                // další kus až po potvrzení (TV mezitím může psát výstup)
                while !zavreno {
                    if try await zpracuj(try await prijmi(limit: cekani)) { break }
                }
                poslano += kus.count
                let pct = poslano * 50 / celkem
                if pct != naposled { naposled = pct; prubeh?(min(Double(poslano) / Double(celkem), 1)) }
            }
        }

        while !zavreno {
            _ = try await zpracuj(try await prijmi(limit: vstup == nil ? limit * 3 : cekani))
        }
        try? await posli(AdbZprava(prikaz: AdbPrikaz.clse, arg0: id, arg1: vzdalene))
        return String(decoding: vystup, as: UTF8.self)
    }

    func zavri() { kanal.zavri() }
}

/// Data na vstup příkazu po kusech (soubor APK, v testech pole bajtů).
final class AdbVstup {
    let velikost: Int
    private let cteni: (Int) throws -> Data?

    init(data: Data) {
        velikost = data.count
        var pozice = 0
        cteni = { n in
            guard pozice < data.count else { return nil }
            let kus = data.subdata(in: pozice..<min(pozice + n, data.count))
            pozice += kus.count
            return kus
        }
    }

    init(soubor: URL) throws {
        let h = try FileHandle(forReadingFrom: soubor)
        velikost = Int(try h.seekToEnd())
        try h.seek(toOffset: 0)
        cteni = { n in
            let kus = try h.read(upToCount: n) ?? Data()
            if kus.isEmpty { try? h.close(); return nil }
            return kus
        }
    }

    func dalsi(_ n: Int) throws -> Data? { try cteni(n) }
}
