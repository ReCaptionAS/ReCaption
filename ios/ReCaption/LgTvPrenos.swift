// Nahrání ReCaptionu do TV LG z iPhonu – přenos a uložené spárování (obrazovka a model jsou v LgNahrani.swift,
// zbývající dny vývojářského režimu v LgRezim.swift). Napsáno znovu 27. 11. 2026 podle chování androidího
// LgInstaller.kt (varianta „telefon“) a společné logiky core/LgInstall přes most LgTv.kt.
//
// Postup jednoho nahrání (LgInstalator.spustit):
//   package  – tv-verze.txt a ReCaption-LG.ipk z vydání latest; balíček musí nést id a verzi z tv-verze.txt,
//   key      – s Passphrase: zašifrovaný klíč z Key Serveru TV (:9991/webos_rsa), odemčený (EVP_BytesToKey + CBC);
//              bez Passphrase: klíč uložený při minulém spárování,
//   connect  – SSH prisoner@TV:9922 knihovnou Citadel, otisk klíče TV se porovná s uloženým (jiný = odmítnout),
//   check    – verze v TV (appinfo.json): stejná nebo novější = jen spustit (nikdy nesnižovat),
//   upload / install / verify – SFTP do /media/developer/temp, kontrola bajtů, luna-send-pub …/dev/install, verze znovu,
//   launch   – spuštění ReCaptionu v TV (nepovedené spuštění není chyba nahrání).
// Celé nahrání má limit LgTv.limitMs (2 min) a jde zrušit. Uložené klíče (UserDefaults lg_ip, lg_hostkey_<ip>,
// Keychain služba cz.recaption.lg, účty klic_<ip> a relace_<ip>) jsou stejné jako dřív – spárování z minula platí dál.
// Na skutečné TV LG zatím neověřeno.

import Foundation
import Network
import CryptoKit
import CommonCrypto
import Compression
import Citadel
import NIOCore
import NIOSSH
import Jadro

/// Chyba nahrání: kód LgError malými písmeny (texty lg_e_<kód>) a případně důvod od TV.
struct LgChyba: Error {
    let kod: String
    var podrobnost: String = ""
}

// MARK: - uložené spárování

/// Keychain aplikace pro TV LG (jedna služba, účet podle druhu údaje a adresy TV).
private enum LgKlicenka {
    static let sluzba = "cz.recaption.lg"

    private static func zaklad(_ ucet: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: sluzba,
         kSecAttrAccount as String: ucet]
    }

    static func cti(_ ucet: String) -> String? {
        var dotaz = zaklad(ucet)
        dotaz[kSecReturnData as String] = true
        dotaz[kSecMatchLimit as String] = kSecMatchLimitOne
        var nalez: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &nalez) == errSecSuccess, let data = nalez as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func zapis(_ ucet: String, _ hodnota: String, pristup: CFString) {
        SecItemDelete(zaklad(ucet) as CFDictionary)
        var nova = zaklad(ucet)
        nova[kSecValueData as String] = Data(hodnota.utf8)
        nova[kSecAttrAccessible as String] = pristup
        SecItemAdd(nova as CFDictionary, nil)
    }
}

/// Spárovaná TV LG: adresa naposledy použité TV, otisk klíče TV (UserDefaults), odemčený klíč SSH a klíč relace
/// vývojářského režimu (Keychain, jen v tomto zařízení).
enum LgUlozeni {
    private static var nastaveni: UserDefaults { .standard }

    static var posledniIp: String {
        get { nastaveni.string(forKey: "lg_ip") ?? "" }
        set { nastaveni.set(newValue, forKey: "lg_ip") }
    }

    static func otisk(_ ip: String) -> String { nastaveni.string(forKey: "lg_hostkey_" + ip) ?? "" }
    static func ulozOtisk(_ ip: String, _ otisk: String) { nastaveni.set(otisk, forKey: "lg_hostkey_" + ip) }

    /// Klíč SSH ve tvaru OpenSSH (nešifrovaný – chrání ho Keychain).
    static func klic(_ ip: String) -> String? { LgKlicenka.cti("klic_" + ip) }
    static func ulozKlic(_ ip: String, _ klic: String) {
        LgKlicenka.zapis("klic_" + ip, klic, pristup: kSecAttrAccessibleWhenUnlockedThisDeviceOnly)
    }

    static func sparovano(_ ip: String) -> Bool { !otisk(ip).isEmpty && klic(ip) != nil }

    /// Klíč relace vývojářského režimu (pro dotaz na zbývající dny a prodloužení).
    static func relace(_ ip: String) -> String? { LgKlicenka.cti("relace_" + ip) }
    static func ulozRelaci(_ ip: String, _ token: String) {
        LgKlicenka.zapis("relace_" + ip, token, pristup: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
    }
}

// MARK: - klíč z Key Serveru

/// Odemčení klíče RSA, který vydává Key Server TV (PEM „Proc-Type: 4,ENCRYPTED“, šifra podle DEK-Info).
enum LgOdemceni {
    /// Klíč šifry podle OpenSSL EVP_BytesToKey: MD5, jedno kolo, sůl = prvních 8 bajtů IV.
    private static func klicSifry(heslo: String, sul: Data, delka: Int) -> Data {
        var vysledek = Data()
        var predchozi = Data()
        let hesloBajty = Data(heslo.utf8)
        while vysledek.count < delka {
            var blok = Data()
            blok.append(predchozi)
            blok.append(hesloBajty)
            blok.append(sul)
            predchozi = Data(Insecure.MD5.hash(data: blok))
            vysledek.append(predchozi)
        }
        return vysledek.prefix(delka)
    }

    /// Dešifrování CBC s doplněním PKCS#7 (CommonCrypto); nil = špatné heslo nebo poškozená data.
    private static func desifruj(_ data: Data, klic: Data, iv: Data, des: Bool) -> Data? {
        let algoritmus = CCAlgorithm(des ? kCCAlgorithm3DES : kCCAlgorithmAES)
        let blok = des ? kCCBlockSize3DES : kCCBlockSizeAES128
        var vystup = Data(count: data.count + blok)
        let misto = vystup.count
        var zapsano = 0
        let stav: CCCryptorStatus = vystup.withUnsafeMutableBytes { cil in
            data.withUnsafeBytes { zdroj in
                klic.withUnsafeBytes { k in
                    iv.withUnsafeBytes { v in
                        CCCrypt(CCOperation(kCCDecrypt), algoritmus, CCOptions(kCCOptionPKCS7Padding),
                                k.baseAddress, k.count, v.baseAddress,
                                zdroj.baseAddress, zdroj.count,
                                cil.baseAddress, misto, &zapsano)
                    }
                }
            }
        }
        guard stav == CCCryptorStatus(kCCSuccess) else { return nil }
        return vystup.prefix(zapsano)
    }

    /// Odemčený klíč ve tvaru OpenSSH (pro Citadel), nebo nil, když Passphrase nesedí.
    static func odemknout(_ pem: LgPem, heslo: String) -> String? {
        guard let iv = Data(base64Encoded: pem.ivBase64), iv.count >= 8,
              let sifrovano = Data(base64Encoded: pem.dataBase64) else { return nil }
        var klic = klicSifry(heslo: heslo, sul: iv.prefix(8), delka: Int(pem.delkaKlice))
        defer { klic.resetBytes(in: 0..<klic.count) }
        guard var der = desifruj(sifrovano, klic: klic, iv: iv, des: pem.algoritmus == "DES-EDE3-CBC") else { return nil }
        defer { der.resetBytes(in: 0..<der.count) }
        // špatné heslo občas projde doplněním – pozná se až podle toho, že vyjde nesmysl místo klíče RSA
        return LgTv.shared.openssh(derBase64: der.base64EncodedString())
    }

    /// Jde klíč PEM s tímto heslem odemknout a načíst knihovnou SSH?
    static func jdeOdemknout(pemText: String, heslo: String) -> Bool {
        guard let pem = LgTv.shared.pem(text: pemText), let klic = odemknout(pem, heslo: heslo) else { return false }
        return (try? Insecure.RSA.PrivateKey(sshRsa: klic)) != nil
    }
}

/// Jedno čtení přes holé TCP (Key Server TV mluví HTTP bez šifrování – přes URLSession by ho iPhone nepustil):
/// pošle požadavek a čte, dokud TV spojení nezavře. Výsledek přijde jen jednou (konec, chyba, limit, zrušení).
private final class LgTcpDotaz: @unchecked Sendable {
    private let spojeni: NWConnection
    private let nejvic: Int
    private let zamek = NSLock()
    private var prijato = Data()
    private var odpovez: ((Result<Data, Error>) -> Void)?

    init(ip: String, port: Int, nejvic: Int) {
        spojeni = NWConnection(host: NWEndpoint.Host(ip), port: NWEndpoint.Port(rawValue: UInt16(port)) ?? 9991, using: .tcp)
        self.nejvic = nejvic
    }

    func posli(_ pozadavek: Data, limit: Double) async throws -> Data {
        try await withCheckedThrowingContinuation { (pokracovani: CheckedContinuation<Data, Error>) in
            zamek.lock()
            odpovez = { pokracovani.resume(with: $0) }
            zamek.unlock()
            spojeni.stateUpdateHandler = { [weak self] stav in
                guard let self else { return }
                switch stav {
                case .ready:
                    self.spojeni.send(content: pozadavek, completion: .contentProcessed { chyba in
                        if chyba != nil { self.skonci(.failure(LgChyba(kod: "key_server"))) } else { self.cti() }
                    })
                case .waiting, .failed:
                    self.skonci(.failure(LgChyba(kod: "key_server")))
                default:
                    break
                }
            }
            spojeni.start(queue: .global(qos: .userInitiated))
            DispatchQueue.global().asyncAfter(deadline: .now() + limit) { [weak self] in
                self?.skonci(.failure(LgChyba(kod: "key_server")))
            }
        }
    }

    func zavri() { skonci(.failure(LgChyba(kod: "cancelled"))) }

    private func cti() {
        spojeni.receive(minimumIncompleteLength: 1, maximumLength: 4096) { [weak self] kus, _, uzavreno, chyba in
            guard let self else { return }
            if let kus, !kus.isEmpty {
                self.zamek.lock()
                self.prijato.append(kus)
                let moc = self.prijato.count > self.nejvic
                self.zamek.unlock()
                if moc { self.skonci(.failure(LgChyba(kod: "key_server"))); return }
            }
            if uzavreno {
                self.zamek.lock()
                let vse = self.prijato
                self.zamek.unlock()
                self.skonci(.success(vse))
            } else if chyba != nil {
                self.skonci(.failure(LgChyba(kod: "key_server")))
            } else {
                self.cti()
            }
        }
    }

    private func skonci(_ vysledek: Result<Data, Error>) {
        zamek.lock()
        let komu = odpovez
        odpovez = nil
        if komu != nil { prijato.resetBytes(in: 0..<prijato.count) }
        zamek.unlock()
        guard let komu else { return }
        spojeni.cancel()
        komu(vysledek)
    }
}

// MARK: - otisk klíče TV

/// Kontrola klíče TV při spojení: první spojení (nic uloženého) věří domácí síti, jinak musí otisk sedět.
private final class LgZnamyKlic: NIOSSHClientServerAuthenticationDelegate, @unchecked Sendable {
    private let ulozeny: String
    private let zamek = NSLock()
    private var _otisk = ""
    private var _jiny = false

    init(ulozeny: String) { self.ulozeny = ulozeny }

    /// Otisk klíče, který TV při spojení ukázala („SHA256:…“ jako ssh-keygen); prázdné = TV ho neukázala.
    var otisk: String { zamek.lock(); defer { zamek.unlock() }; return _otisk }
    /// TV ukázala jiný klíč, než jaký je uložený.
    var jiny: Bool { zamek.lock(); defer { zamek.unlock() }; return _jiny }

    func validateHostKey(hostKey: NIOSSHPublicKey, validationCompletePromise: EventLoopPromise<Void>) {
        // „ssh-rsa AAAA… [komentář]“ – prostřední část je klíč v tvaru SSH v base64
        let slova = String(openSSHPublicKey: hostKey).split(separator: " ")
        guard slova.count >= 2, let surovy = Data(base64Encoded: String(slova[1])) else {
            validationCompletePromise.fail(LgChyba(kod: "ssh"))
            return
        }
        let videny = "SHA256:" + Data(SHA256.hash(data: surovy)).base64EncodedString().replacingOccurrences(of: "=", with: "")
        let sedi = LgTv.shared.otiskOk(ulozeny: ulozeny, videny: videny)
        zamek.lock()
        _otisk = videny
        _jiny = !sedi
        zamek.unlock()
        if sedi { validationCompletePromise.succeed(()) } else { validationCompletePromise.fail(LgChyba(kod: "host_changed")) }
    }
}

// MARK: - balíček .ipk

/// Čtení balíčku .ipk (archiv ar se členy control.tar.gz a data.tar.gz) – jen pro kontrolu id a verze.
enum LgIpkCteni {
    /// Soubor [cesta] uvnitř člena [clen]; nil = chybí nebo je balíček poškozený.
    static func soubor(_ ipk: Data, clen: String, cesta: String) -> Data? {
        let bajty = [UInt8](ipk)
        guard let gz = clenAr(bajty, clen), let tar = rozbalGzip(gz) else { return nil }
        return souborTar(tar, cesta)
    }

    private static func text(_ b: ArraySlice<UInt8>) -> String {
        String(decoding: b, as: UTF8.self).trimmingCharacters(in: CharacterSet(charactersIn: " \0"))
    }

    /// Člen archivu ar: hlavičky po 60 bajtech (jméno 16, …, velikost 10 desítkově), data zarovnaná na sudou délku.
    private static func clenAr(_ b: [UInt8], _ jmeno: String) -> [UInt8]? {
        guard b.count >= 8, Array(b[0..<8]) == Array("!<arch>\n".utf8) else { return nil }
        var pozice = 8
        while pozice + 60 <= b.count {
            let nazev = text(b[pozice..<(pozice + 16)])
            guard let velikost = Int(text(b[(pozice + 48)..<(pozice + 58)])), velikost >= 0 else { return nil }
            let zacatek = pozice + 60
            guard zacatek + velikost <= b.count else { return nil }
            if nazev == jmeno || nazev == jmeno + "/" { return Array(b[zacatek..<(zacatek + velikost)]) }
            pozice = zacatek + velikost + (velikost % 2)
        }
        return nil
    }

    /// gzip (RFC 1952): hlavička s volitelnými poli, data deflate a na konci CRC a délka – rozbalí Compression.
    private static func rozbalGzip(_ g: [UInt8]) -> [UInt8]? {
        guard g.count >= 18, g[0] == 0x1f, g[1] == 0x8b, g[2] == 8 else { return nil }
        let priznaky = g[3]
        var i = 10
        if priznaky & 4 != 0 {
            guard i + 2 <= g.count else { return nil }
            i += 2 + Int(g[i]) + Int(g[i + 1]) << 8
        }
        for bit: UInt8 in [8, 16] where priznaky & bit != 0 {
            while i < g.count, g[i] != 0 { i += 1 }
            i += 1
        }
        if priznaky & 2 != 0 { i += 2 }
        guard i < g.count - 8 else { return nil }
        let n = g.count
        let delka = Int(g[n - 4]) | Int(g[n - 3]) << 8 | Int(g[n - 2]) << 16 | Int(g[n - 1]) << 24
        guard delka > 0, delka <= 32 * 1024 * 1024 else { return nil }
        let deflate = Array(g[i..<(n - 8)])
        var vystup = [UInt8](repeating: 0, count: delka + 1)
        let hotovo = vystup.withUnsafeMutableBufferPointer { cil in
            deflate.withUnsafeBufferPointer { zdroj in
                compression_decode_buffer(cil.baseAddress!, cil.count, zdroj.baseAddress!, zdroj.count, nil, COMPRESSION_ZLIB)
            }
        }
        guard hotovo == delka else { return nil }
        return Array(vystup.prefix(delka))
    }

    /// Soubor z archivu tar: hlavičky po 512 bajtech (jméno, předpona ustar, velikost osmičkově), data po 512.
    private static func souborTar(_ t: [UInt8], _ hledana: String) -> Data? {
        func bezTecky(_ s: String) -> String { s.hasPrefix("./") ? String(s.dropFirst(2)) : s }
        let cil = bezTecky(hledana)
        var pozice = 0
        while pozice + 512 <= t.count {
            let hlavicka = t[pozice..<(pozice + 512)]
            if hlavicka.allSatisfy({ $0 == 0 }) { return nil }
            var jmeno = text(t[pozice..<(pozice + 100)])
            let predpona = text(t[(pozice + 345)..<(pozice + 500)])
            if !predpona.isEmpty { jmeno = predpona + "/" + jmeno }
            guard let velikost = Int(text(t[(pozice + 124)..<(pozice + 136)]), radix: 8) else { return nil }
            let zacatek = pozice + 512
            guard zacatek + velikost <= t.count else { return nil }
            let druh = t[pozice + 156]
            if (druh == 0 || druh == UInt8(ascii: "0")) && bezTecky(jmeno) == cil {
                return Data(t[zacatek..<(zacatek + velikost)])
            }
            pozice = zacatek + (velikost + 511) / 512 * 512
        }
        return nil
    }
}

// MARK: - nahrání

/// Jedno nahrání do TV LG (instance = jeden pokus). [zrusit] jde volat odkudkoli.
final class LgInstalator: @unchecked Sendable {
    struct Vysledek: Sendable { let akce: String; let verze: String; let spusteno: Bool }

    private let zamek = NSLock()
    private var _zruseno = false
    private var _pozde = false
    private var ssh: SSHClient?
    private var dotaz: LgTcpDotaz?
    private var krok = "package"

    /// Pro zkoušku odemčení klíče (ReCaptionTests).
    static func zkusOdemknout(pemText: String, heslo: String) -> Bool { LgOdemceni.jdeOdemknout(pemText: pemText, heslo: heslo) }

    func zrusit() {
        zamek.lock(); _zruseno = true; zamek.unlock()
        zavritVse()
    }

    private var zruseno: Bool { zamek.lock(); defer { zamek.unlock() }; return _zruseno }
    private var pozde: Bool { zamek.lock(); defer { zamek.unlock() }; return _pozde }

    private func zavritVse() {
        zamek.lock()
        let s = ssh, d = dotaz
        ssh = nil; dotaz = nil
        zamek.unlock()
        d?.zavri()
        if let s { Task { try? await s.close() } }
    }

    /// Zrušeno nebo po limitu = konec (volá se před každým krokem a při čtení).
    private func pokracovat() throws {
        if zruseno { throw LgChyba(kod: "cancelled") }
        if pozde { throw LgChyba(kod: "timeout") }
    }

    /// Chyba, kterou uvidí hráč: zrušení a limit mají přednost, jinak naše chyba, jinak podle kroku.
    private func chybaPro(_ e: Error) -> LgChyba {
        if zruseno { return LgChyba(kod: "cancelled") }
        if pozde { return LgChyba(kod: "timeout") }
        if let lg = e as? LgChyba { return lg }
        switch krok {
        case "package": return LgChyba(kod: "package")
        case "key": return LgChyba(kod: "key_server")
        case "connect": return LgChyba(kod: "ssh")
        case "upload": return LgChyba(kod: "transfer")
        case "install": return LgChyba(kod: "install")
        default: return LgChyba(kod: "verify")
        }
    }

    func spustit(ipText: String, passphrase: String, znovu: Bool, krok hlasit: @escaping (String) -> Void) async throws -> Vysledek {
        let adresa = LgTv.shared.adresa(text: ipText)
        guard adresa.ok else { throw LgChyba(kod: adresa.chyba, podrobnost: adresa.podrobnost) }
        let hesla = LgTv.shared.passphrase(text: passphrase)
        guard hesla.ok else { throw LgChyba(kod: hesla.chyba) }
        let kandidati = hesla.hodnota.split(separator: "\n").map(String.init).filter { !$0.isEmpty }
        if znovu && kandidati.isEmpty { throw LgChyba(kod: "passphrase") }

        let hlidac = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(LgTv.shared.limitMs) * 1_000_000)
            guard let self, !Task.isCancelled else { return }
            self.zamek.lock(); self._pozde = true; self.zamek.unlock()
            self.zavritVse()
        }
        defer { hlidac.cancel(); zavritVse() }
        do {
            return try await postup(adresa.hodnota, kandidati, znovu: znovu, hlasit: hlasit)
        } catch {
            throw chybaPro(error)
        }
    }

    private func postup(_ ip: String, _ kandidati: [String], znovu: Bool, hlasit: @escaping (String) -> Void) async throws -> Vysledek {
        func dalsi(_ k: String) throws {
            try pokracovat()
            zamek.lock(); krok = k; zamek.unlock()
            hlasit(k)
        }

        try dalsi("package")
        let (verzeBalicku, balicek) = try await stahnoutBalicek()

        try dalsi("key")
        let klicSsh: String
        if kandidati.isEmpty {
            guard LgUlozeni.sparovano(ip), let ulozeny = LgUlozeni.klic(ip) else { throw LgChyba(kod: "not_paired") }
            klicSsh = ulozeny
        } else {
            let pemText = try await klicZKeyServeru(ip)
            guard let pem = LgTv.shared.pem(text: pemText) else { throw LgChyba(kod: "key_server") }
            guard let odemceny = kandidati.lazy.compactMap({ LgOdemceni.odemknout(pem, heslo: $0) }).first
            else { throw LgChyba(kod: "passphrase") }
            klicSsh = odemceny
        }

        try dalsi("connect")
        let spojeni = try await pripojit(ip, klicSsh, ulozenyOtisk: znovu ? "" : LgUlozeni.otisk(ip))
        await LgInstalator.ulozRelaci(spojeni, ip: ip)

        try dalsi("check")
        let vTv = try await verzeVTv(spojeni)
        let rozhodnuti = LgTv.shared.rozhodnout(vTv: vTv ?? "", balicek: verzeBalicku)
        guard rozhodnuti.ok else { throw LgChyba(kod: rozhodnuti.chyba, podrobnost: rozhodnuti.podrobnost) }
        let akce = rozhodnuti.hodnota
        if akce == "LAUNCH" || akce == "LAUNCH_NEWER" {
            try dalsi("launch")
            return Vysledek(akce: akce, verze: vTv ?? verzeBalicku, spusteno: await spustitVTv(spojeni))
        }

        try await nahrat(spojeni, balicek, verze: verzeBalicku, dalsi: dalsi)
        try dalsi("launch")
        return Vysledek(akce: akce, verze: verzeBalicku, spusteno: await spustitVTv(spojeni))
    }

    // MARK: balíček

    /// Číslo verze a balíček z vydání latest; balíček musí nést stejné id i verzi (jinak by se v TV verze mohla snížit).
    private func stahnoutBalicek() async throws -> (String, Data) {
        let verzeData = try await stahni(LgTv.shared.verzeAdresa, nejvic: 64)
        let verze = LgTv.shared.verzeBalicku(text: String(decoding: verzeData, as: UTF8.self))
        guard verze.ok else { throw LgChyba(kod: "package") }
        try pokracovat()
        let ipk = try await stahni(LgTv.shared.balicekAdresa, nejvic: Int(LgTv.shared.balicekMax))
        guard let control = LgIpkCteni.soubor(ipk, clen: "control.tar.gz", cesta: "control"),
              let appinfo = LgIpkCteni.soubor(ipk, clen: "data.tar.gz", cesta: LgTv.shared.appinfoVBalicku),
              LgTv.shared.balicekSedi(control: String(decoding: control, as: UTF8.self),
                                      appinfo: String(decoding: appinfo, as: UTF8.self), verze: verze.hodnota)
        else { throw LgChyba(kod: "package") }
        return (verze.hodnota, ipk)
    }

    private func stahni(_ adresa: String, nejvic: Int) async throws -> Data {
        guard let url = URL(string: adresa) else { throw LgChyba(kod: "package") }
        let pozadavek = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 30)
        let (data, odpoved) = try await URLSession.shared.data(for: pozadavek)
        guard (odpoved as? HTTPURLResponse)?.statusCode == 200, !data.isEmpty, data.count <= nejvic else {
            throw LgChyba(kod: "package")
        }
        return data
    }

    // MARK: klíč a spojení

    private func klicZKeyServeru(_ ip: String) async throws -> String {
        let d = LgTcpDotaz(ip: ip, port: Int(LgTv.shared.klicPort), nejvic: 24_576)
        zamek.lock(); dotaz = d; zamek.unlock()
        defer { zamek.lock(); dotaz = nil; zamek.unlock() }
        let pozadavek = "GET /webos_rsa HTTP/1.0\r\nHost: \(ip):\(LgTv.shared.klicPort)\r\nConnection: close\r\n\r\n"
        var odpoved = try await d.posli(Data(pozadavek.utf8), limit: 6)
        defer { odpoved.resetBytes(in: 0..<odpoved.count) }
        try pokracovat()
        let klic = LgTv.shared.klicZOdpovedi(odpovedBase64: odpoved.base64EncodedString())
        guard klic.ok else { throw LgChyba(kod: klic.chyba) }
        return klic.hodnota
    }

    private func pripojit(_ ip: String, _ klicSsh: String, ulozenyOtisk: String) async throws -> SSHClient {
        let rsa = try Insecure.RSA.PrivateKey(sshRsa: klicSsh)
        let znamy = LgZnamyKlic(ulozeny: ulozenyOtisk)
        let klient: SSHClient
        do {
            klient = try await SSHClient.connect(
                host: ip,
                port: Int(LgTv.shared.sshPort),
                authenticationMethod: .rsa(username: LgTv.shared.sshUzivatel, privateKey: rsa),
                hostKeyValidator: .custom(znamy),
                reconnect: .never,
                algorithms: .all,
                connectTimeout: .seconds(10))
        } catch {
            if znamy.jiny { throw LgChyba(kod: "host_changed") }
            throw error
        }
        zamek.lock(); ssh = klient; zamek.unlock()
        try pokracovat()
        let otisk = znamy.otisk
        guard !otisk.isEmpty else { throw LgChyba(kod: "ssh") }
        // spárování se mění jen po úspěšném spojení
        LgUlozeni.ulozOtisk(ip, otisk)
        LgUlozeni.ulozKlic(ip, klicSsh)
        LgUlozeni.posledniIp = ip
        return klient
    }

    /// Klíč relace vývojářského režimu (pro zbývající dny); nepovede se = nevadí.
    static func ulozRelaci(_ klient: SSHClient, ip: String) async {
        guard let obsah = try? await LgInstalator.precti(klient, LgPomoc.shared.cestaRelace, nejvic: 1024) else {
            Zaznam.pis("LGDEV|klíč relace nejde přečíst")
            return
        }
        let token = LgPomoc.shared.klicRelace(text: String(decoding: obsah, as: UTF8.self))
        if !token.isEmpty { LgUlozeni.ulozRelaci(ip, token) }
    }

    /// Soubor z TV přes SFTP; nil = soubor v TV není. Delší než [nejvic] = chyba ověření.
    private static func precti(_ klient: SSHClient, _ cesta: String, nejvic: Int) async throws -> Data? {
        let sftp = try await klient.openSFTP()
        let buf: ByteBuffer
        do {
            buf = try await sftp.withFile(filePath: cesta, flags: .read) { try await $0.readAll() }
        } catch let stav as SFTPMessage.Status where stav.errorCode == .noSuchFile {
            try? await sftp.close()
            return nil
        } catch {
            try? await sftp.close()
            throw error
        }
        try? await sftp.close()
        guard buf.readableBytes <= nejvic else { throw LgChyba(kod: "verify") }
        return Data(buf.getBytes(at: buf.readerIndex, length: buf.readableBytes) ?? [])
    }

    /// Verze ReCaptionu v TV; nil = v TV není.
    private func verzeVTv(_ klient: SSHClient) async throws -> String? {
        guard let appinfo = try await LgInstalator.precti(klient, LgTv.shared.appinfoCesta, nejvic: 16_384) else { return nil }
        let v = LgTv.shared.nainstalovanaVerze(appinfo: String(decoding: appinfo, as: UTF8.self))
        guard v.ok else { throw LgChyba(kod: v.chyba, podrobnost: v.podrobnost) }
        return v.hodnota
    }

    // MARK: nahrání, instalace, spuštění

    private func nahrat(_ klient: SSHClient, _ balicek: Data, verze: String, dalsi: (String) throws -> Void) async throws {
        try dalsi("upload")
        let cesta = LgTv.shared.docasnaSlozka + "/recaption-" + UUID().uuidString.lowercased() + ".ipk"
        guard let prikaz = LgTv.shared.prikazInstalace(cesta: cesta) else { throw LgChyba(kod: "install") }
        let sftp = try await klient.openSFTP()
        var predano = false
        var potvrzeno = false
        do {
            try? await sftp.createDirectory(atPath: LgTv.shared.docasnaSlozka)   // nejspíš už je
            let bajty = [UInt8](balicek)
            try await sftp.withFile(filePath: cesta, flags: [.write, .create, .truncate]) { soubor in
                try await soubor.write(ByteBuffer(bytes: bajty))
            }
            try pokracovat()
            let zpet = try await sftp.withFile(filePath: cesta, flags: .read) { try await $0.readAll() }
            guard zpet.readableBytes == bajty.count,
                  zpet.getBytes(at: zpet.readerIndex, length: zpet.readableBytes) == bajty else { throw LgChyba(kod: "transfer") }

            try dalsi("install")
            predano = true
            try await luna(klient, prikaz) { radek in
                let u = LgTv.shared.udalostInstalace(radek: radek)
                guard u.ok else { throw LgChyba(kod: u.chyba, podrobnost: u.podrobnost) }
                return u.hodnota == "1"
            }
            potvrzeno = true

            try dalsi("verify")
            guard try await verzeVTv(klient) == verze else { throw LgChyba(kod: "verify") }
        } catch {
            await uklid(sftp, cesta, smazat: !predano || potvrzeno)
            throw error
        }
        await uklid(sftp, cesta, smazat: true)
    }

    /// Dočasný balíček smazat, jen když ho TV nemůže ještě číst (instalace nepožádána, nebo potvrzená).
    private func uklid(_ sftp: SFTPClient, _ cesta: String, smazat: Bool) async {
        if smazat { try? await sftp.remove(at: cesta) }
        try? await sftp.close()
    }

    private func spustitVTv(_ klient: SSHClient) async -> Bool {
        var spusteno = false
        do {
            try await luna(klient, LgTv.shared.prikazSpusteni()) { radek in
                switch LgTv.shared.spusteni(radek: radek) {
                case 1: spusteno = true; return true
                case -1: spusteno = false; return true
                default: return false
                }
            }
        } catch {
            return false
        }
        return spusteno
    }

    /// Příkaz v TV a čtení jeho výstupu po řádcích; [hotovo] rozhodne každý neprázdný řádek. Bez rozhodnutí = chyba instalace.
    private func luna(_ klient: SSHClient, _ prikaz: String, hotovo: (String) throws -> Bool) async throws {
        var rozepsany = Data()
        var celkem = 0
        func posoud(_ radek: Data) throws -> Bool {
            let text = String(decoding: radek, as: UTF8.self)
            // `try` před celým výrazem – && je rethrows a s `try` jen uvnitř závorky Swift výraz nepřeloží
            if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return false }
            return try hotovo(text)
        }
        for try await vystup in try await klient.executeCommandStream(prikaz) {
            try pokracovat()
            guard case .stdout(let buf) = vystup else { continue }
            let kus = buf.getBytes(at: buf.readerIndex, length: buf.readableBytes) ?? []
            celkem += kus.count
            if celkem > 65_536 { throw LgChyba(kod: "install") }
            rozepsany.append(contentsOf: kus)
            while let konec = rozepsany.firstIndex(of: 10) {
                let radek = rozepsany[rozepsany.startIndex..<konec]
                rozepsany = Data(rozepsany[(konec + 1)...])
                if try posoud(Data(radek)) { return }
            }
        }
        if try posoud(rozepsany) { return }
        throw LgChyba(kod: "install")
    }
}

// MARK: - služba LG (vývojářský režim)

/// Dotaz na službu LG s klíčem relace (zbývající doba / prodloužení): jen HTTPS, bez přesměrování, tělo nejvýš 16 kB.
/// Adresa s klíčem se nikam nezapisuje.
enum LgSluzba {
    private final class BezPresmerovani: NSObject, URLSessionTaskDelegate {
        func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                        newRequest request: URLRequest) async -> URLRequest? { nil }
    }

    static func zeptat(_ zaklad: String, _ token: String) async -> String? {
        guard token.range(of: "^[A-Za-z0-9]{8,256}$", options: .regularExpression) != nil,
              let url = URL(string: zaklad + token), url.scheme == "https" else { return nil }
        var pozadavek = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8)
        pozadavek.httpMethod = "GET"
        guard let (telo, odpoved) = try? await URLSession.shared.data(for: pozadavek, delegate: BezPresmerovani()),
              (odpoved as? HTTPURLResponse)?.statusCode == 200, telo.count <= 16_384 else { return nil }
        return String(decoding: telo, as: UTF8.self)
    }
}
