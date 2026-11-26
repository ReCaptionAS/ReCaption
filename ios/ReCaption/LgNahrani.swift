// Nahrání ReCaptionu do TV LG ve vývojářském režimu z iPhonu – stejný postup jako LgInstaller.kt na Androidu (JSch):
//  1. balíček pro TV z vydání latest (iPhone ho v sobě nemá): tv-verze.txt + ReCaption-LG.ipk,
//  2. zašifrovaný klíč z Key Serveru TV (http://<ip>:9991/webos_rsa, čte se přímo z TCP – bez ATS), odemčený Passphrase
//     z aplikace Developer Mode (EVP_BytesToKey s MD5 + AES-CBC přes CommonCrypto; Passphrase se neukládá),
//  3. SSH prisoner@<ip>:9922 knihovnou Citadel (podpis ssh-rsa se SHA-1 – jiný starší TV neumí), otisk klíče TV
//     se zapamatuje a jeho změna se odmítne,
//  4. verze v TV: stejná nebo novější = jen spustit (nikdy nesnižovat), jinak SFTP do /media/developer/temp, kontrola
//     bajtů, instalace luna-send-pub …/dev/install, kontrola verze a spuštění.
// Rozhodování a tvary zpráv jsou ve společné logice (most LgTv.kt → core/LgInstall.kt). Limit 2 minuty, jde zrušit.
// Na skutečné TV LG zatím neověřeno.

import SwiftUI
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

/// Uložené spárování s TV: klíč SSH (už odemčený, ve tvaru OpenSSH) v Keychain, otisk klíče TV a adresa v UserDefaults.
enum LgUlozeni {
    private static let sluzba = "cz.recaption.lg"

    static var posledniIp: String {
        get { UserDefaults.standard.string(forKey: "lg_ip") ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: "lg_ip") }
    }

    static func otisk(_ ip: String) -> String { UserDefaults.standard.string(forKey: "lg_hostkey_" + ip) ?? "" }
    static func ulozOtisk(_ ip: String, _ otisk: String) { UserDefaults.standard.set(otisk, forKey: "lg_hostkey_" + ip) }

    static func sparovano(_ ip: String) -> Bool { !otisk(ip).isEmpty && klic(ip) != nil }

    static func klic(_ ip: String) -> String? {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: sluzba, kSecAttrAccount as String: "klic_" + ip,
                                     kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var vysledek: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess, let d = vysledek as? Data else { return nil }
        return String(data: d, encoding: .utf8)
    }

    static func ulozKlic(_ ip: String, _ klic: String) {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: sluzba, kSecAttrAccount as String: "klic_" + ip]
        SecItemDelete(dotaz as CFDictionary)
        var pridat = dotaz
        pridat[kSecValueData as String] = Data(klic.utf8)
        pridat[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        SecItemAdd(pridat as CFDictionary, nil)
    }
}

/// Kontrola otisku klíče TV (jako HostKeys v LgInstaller.kt): první spojení otisk zapamatuje, jiný otisk = odmítnout.
private final class LgOtiskTv: NIOSSHClientServerAuthenticationDelegate {
    private let znamy: String
    private let zamek = NSLock()
    private var _videny = ""
    private var _zmenen = false

    init(znamy: String) { self.znamy = znamy }

    var videny: String { zamek.lock(); defer { zamek.unlock() }; return _videny }
    var zmenen: Bool { zamek.lock(); defer { zamek.unlock() }; return _zmenen }

    func validateHostKey(hostKey: NIOSSHPublicKey, validationCompletePromise: EventLoopPromise<Void>) {
        // „ssh-rsa AAAA…“ – base64 je klíč v tvaru SSH, otisk SHA256:… jako ssh-keygen (a Android)
        let casti = String(openSSHPublicKey: hostKey).split(separator: " ")
        guard casti.count >= 2, let blob = Data(base64Encoded: String(casti[1])) else {
            validationCompletePromise.fail(LgChyba(kod: "ssh"))
            return
        }
        let otisk = "SHA256:" + Data(SHA256.hash(data: blob)).base64EncodedString().replacingOccurrences(of: "=", with: "")
        zamek.lock()
        _videny = otisk
        let ok = LgTv.shared.otiskOk(ulozeny: znamy, videny: otisk)
        if !ok { _zmenen = true }
        zamek.unlock()
        if ok { validationCompletePromise.succeed(()) } else { validationCompletePromise.fail(LgChyba(kod: "host_changed")) }
    }
}

/// Jedno nahrání do TV. Volat z úlohy na pozadí (async); [zrusit] jde odkudkoli.
final class LgInstalator: @unchecked Sendable {
    struct Vysledek: Sendable { let akce: String; let verze: String; let spusteno: Bool }

    private let zamek = NSLock()
    private var klient: SSHClient?
    private var spojeniKlic: NWConnection?
    private var _zruseno = false
    private var _vyprselo = false
    private var faze = "package"

    private var zruseno: Bool { zamek.lock(); defer { zamek.unlock() }; return _zruseno }
    private var vyprselo: Bool { zamek.lock(); defer { zamek.unlock() }; return _vyprselo }

    func zrusit() {
        zamek.lock(); _zruseno = true; let k = klient; let c = spojeniKlic; zamek.unlock()
        c?.cancel()
        if let k { Task { try? await k.close() } }
    }

    private func kontrola() throws {
        if zruseno { throw LgChyba(kod: "cancelled") }
        if vyprselo { throw LgChyba(kod: "timeout") }
    }

    /// [passphrase] prázdná = použít uložené spárování. [znovu] = hráč potvrdil, že TV má nový klíč – starý otisk se zapomene.
    func spustit(ipText: String, passphrase: String, znovu: Bool, krok: @escaping (String) -> Void) async throws -> Vysledek {
        let limit = UInt64(LgTv.shared.limitMs) * 1_000_000
        let hlidac = Task { [weak self] in
            try? await Task.sleep(nanoseconds: limit)
            guard let self, !Task.isCancelled else { return }
            self.zamek.lock(); self._vyprselo = true; let k = self.klient; let c = self.spojeniKlic; self.zamek.unlock()
            c?.cancel()
            if let k { try? await k.close() }
        }
        func step(_ f: String) throws {
            try kontrola()
            faze = f
            Zaznam.pis("LG|krok \(f)")
            krok(f)
        }
        defer {
            hlidac.cancel()
            zamek.lock(); let k = klient; klient = nil; zamek.unlock()
            if let k { Task { try? await k.close() } }
        }
        do {
            let a = LgTv.shared.adresa(text: ipText)
            guard a.ok else { throw LgChyba(kod: a.chyba) }
            let ip = a.hodnota
            let p = LgTv.shared.passphrase(text: passphrase)
            guard p.ok else { throw LgChyba(kod: p.chyba) }
            let kandidati = p.hodnota.isEmpty ? [] : p.hodnota.components(separatedBy: "\n")
            if znovu && kandidati.isEmpty { throw LgChyba(kod: "passphrase") }

            try step("package")
            let (verze, balicek) = try await stahnoutBalicek()

            try step("key")
            let klicSsh: String
            if kandidati.isEmpty {
                guard !znovu, LgUlozeni.sparovano(ip), let k = LgUlozeni.klic(ip) else { throw LgChyba(kod: "not_paired") }
                klicSsh = k
            } else {
                let text = try await klicZTv(ip)
                guard let pem = LgTv.shared.pem(text: text) else { throw LgChyba(kod: "key_server") }
                guard let k = kandidati.lazy.compactMap({ Self.odemknout(pem, heslo: $0) }).first else { throw LgChyba(kod: "passphrase") }
                klicSsh = k
            }

            try step("connect")
            let otisk = LgOtiskTv(znamy: znovu ? "" : LgUlozeni.otisk(ip))
            let rsa = try Insecure.RSA.PrivateKey(sshRsa: klicSsh)
            let ssh: SSHClient
            do {
                ssh = try await SSHClient.connect(
                    host: ip,
                    port: Int(LgTv.shared.sshPort),
                    authenticationMethod: .rsa(username: LgTv.shared.sshUzivatel, privateKey: rsa),
                    hostKeyValidator: .custom(otisk),
                    reconnect: .never,
                    algorithms: .all,
                    connectTimeout: .seconds(10))
            } catch {
                if otisk.zmenen { throw LgChyba(kod: "host_changed") }
                throw error
            }
            zamek.lock(); klient = ssh; zamek.unlock()
            guard !otisk.videny.isEmpty else { throw LgChyba(kod: "ssh") }
            // První spojení důvěřuje domácí síti; pozdější změnu klíče TV odmítáme (viz výše).
            LgUlozeni.ulozOtisk(ip, otisk.videny)
            LgUlozeni.ulozKlic(ip, klicSsh)
            LgUlozeni.posledniIp = ip
            // klíč relace pro dny vývojářského režimu a prodlužování (LgRezim); nepovede se = nevadí
            await LgRezim.prectiRelaci(ssh, ip: ip)

            try step("check")
            let vTv = try await nainstalovanaVerze(ssh)
            let r = LgTv.shared.rozhodnout(vTv: vTv ?? "", balicek: verze)
            guard r.ok else { throw LgChyba(kod: r.chyba) }
            if r.hodnota == "LAUNCH" || r.hodnota == "LAUNCH_NEWER" {
                try step("launch")
                return Vysledek(akce: r.hodnota, verze: vTv ?? verze, spusteno: await spustitVTv(ssh))
            }
            try await nainstalovat(ssh, balicek: balicek, verze: verze, step: step)
            try step("launch")
            return Vysledek(akce: r.hodnota, verze: verze, spusteno: await spustitVTv(ssh))
        } catch {
            if zruseno { throw LgChyba(kod: "cancelled") }
            if let e = error as? LgChyba { throw e }
            if vyprselo { throw LgChyba(kod: "timeout") }
            Zaznam.pis("LG|chyba v kroku \(faze): \(type(of: error))")
            switch faze {
            case "package": throw LgChyba(kod: "package")
            case "key": throw LgChyba(kod: "key_server")
            case "connect": throw LgChyba(kod: "ssh")
            case "upload": throw LgChyba(kod: "transfer")
            case "install": throw LgChyba(kod: "install")
            default: throw LgChyba(kod: "verify")
            }
        }
    }

    // MARK: balíček

    private func stahnoutBalicek() async throws -> (String, Data) {
        func stahni(_ adresa: String, max: Int) async throws -> Data {
            guard let url = URL(string: adresa) else { throw LgChyba(kod: "package") }
            var pozadavek = URLRequest(url: url)
            pozadavek.timeoutInterval = 30
            pozadavek.cachePolicy = .reloadIgnoringLocalCacheData
            let (data, odpoved) = try await URLSession.shared.data(for: pozadavek)
            guard (odpoved as? HTTPURLResponse)?.statusCode == 200, data.count <= max else { throw LgChyba(kod: "package") }
            return data
        }
        let text = String(decoding: try await stahni(LgTv.shared.verzeAdresa, max: 64), as: UTF8.self)
        let v = LgTv.shared.verzeBalicku(text: text)
        guard v.ok else { throw LgChyba(kod: "package") }
        try kontrola()
        let data = try await stahni(LgTv.shared.balicekAdresa, max: Int(LgTv.shared.balicekMax))
        guard data.count > 8, data.prefix(8) == Data("!<arch>\n".utf8) else { throw LgChyba(kod: "package") }
        // id a verze uvnitř balíčku (control + appinfo.json) jako TvUpdate.checkLg – starší balíček z mezipaměti se nenahraje
        guard let control = LgIpkCteni.soubor(data, clen: "control.tar.gz", cesta: "control"),
              let appinfo = LgIpkCteni.soubor(data, clen: "data.tar.gz", cesta: LgTv.shared.appinfoVBalicku),
              LgTv.shared.balicekSedi(control: String(decoding: control, as: UTF8.self),
                                      appinfo: String(decoding: appinfo, as: UTF8.self), verze: v.hodnota) else {
            Zaznam.pis("LG|balíček nesedí s verzí \(v.hodnota)")
            throw LgChyba(kod: "package")
        }
        return (v.hodnota, data)
    }

    // MARK: klíč z TV

    /// GET /webos_rsa z Key Serveru TV přímo přes TCP (HTTP bez šifrování jen v domácí síti; ATS se netýká).
    private func klicZTv(_ ip: String) async throws -> String {
        guard let port = NWEndpoint.Port(rawValue: UInt16(LgTv.shared.klicPort)) else { throw LgChyba(kod: "key_server") }
        let c = NWConnection(host: NWEndpoint.Host(ip), port: port, using: .tcp)
        zamek.lock(); spojeniKlic = c; zamek.unlock()
        defer { c.cancel(); zamek.lock(); spojeniKlic = nil; zamek.unlock() }
        let fronta = DispatchQueue(label: "cz.recaption.lg.klic")
        let odpoved: Data? = await withCheckedContinuation { pokracovani in
            let cteni = LgCteniKlice(c) { pokracovani.resume(returning: $0) }
            c.stateUpdateHandler = { stav in
                switch stav {
                case .ready:
                    let pozadavek = "GET /webos_rsa HTTP/1.0\r\nHost: \(ip):\(LgTv.shared.klicPort)\r\nConnection: close\r\n\r\n"
                    c.send(content: Data(pozadavek.utf8), completion: .contentProcessed { e in
                        if e != nil { cteni.dokoncit(nil) } else { cteni.cti() }
                    })
                case .failed, .cancelled:
                    cteni.dokoncit(nil)
                default:
                    break
                }
            }
            c.start(queue: fronta)
            fronta.asyncAfter(deadline: .now() + 6) { cteni.dokoncit(nil) }
        }
        try kontrola()
        guard let odpoved else { throw LgChyba(kod: "key_server") }
        let k = LgTv.shared.klicZOdpovedi(odpovedBase64: odpoved.base64EncodedString())
        guard k.ok else { throw LgChyba(kod: k.chyba) }
        return k.hodnota
    }

    /// Odemkne klíč z Key Serveru Passphrase [heslo] (EVP_BytesToKey: MD5, jedno kolo, sůl = prvních 8 bajtů IV – jako
    /// OpenSSL a JSch u „Proc-Type: 4,ENCRYPTED“) a převede ho na OpenSSH pro Citadel; špatná Passphrase = nil.
    static func odemknout(_ pem: LgPem, heslo: String) -> String? {
        guard let iv = Data(base64Encoded: pem.ivBase64), let data = Data(base64Encoded: pem.dataBase64), iv.count >= 8 else { return nil }
        let delka = Int(pem.delkaKlice)
        let sul = iv.prefix(8)
        var klic = Data()
        var posledni = Data()
        while klic.count < delka {
            var vstup = posledni
            vstup.append(Data(heslo.utf8))
            vstup.append(sul)
            posledni = Data(Insecure.MD5.hash(data: vstup))
            klic.append(posledni)
        }
        klic = klic.prefix(delka)
        let des = pem.algoritmus == "DES-EDE3-CBC"
        let algoritmus = CCAlgorithm(des ? kCCAlgorithm3DES : kCCAlgorithmAES)
        var vystup = Data(count: data.count + (des ? kCCBlockSize3DES : kCCBlockSizeAES128))
        let kapacita = vystup.count
        var pocet = 0
        let stav = vystup.withUnsafeMutableBytes { o in
            klic.withUnsafeBytes { k in
                iv.withUnsafeBytes { v in
                    data.withUnsafeBytes { d in
                        CCCrypt(CCOperation(kCCDecrypt), algoritmus, CCOptions(kCCOptionPKCS7Padding),
                                k.baseAddress, k.count, v.baseAddress, d.baseAddress, d.count,
                                o.baseAddress, kapacita, &pocet)
                    }
                }
            }
        }
        klic.resetBytes(in: 0..<klic.count)
        guard stav == CCCryptorStatus(kCCSuccess) else { return nil }
        let der = vystup.prefix(pocet)
        defer { vystup.resetBytes(in: 0..<vystup.count) }
        return LgTv.shared.openssh(derBase64: der.base64EncodedString())
    }

    /// Pro testy (ReCaptionTests): PEM jako z Key Serveru → odemknout → klíč, který Citadel načte. Jen řetězce, ať test
    /// nemusí importovat Jadro ani Citadel.
    static func zkusOdemknout(pemText: String, heslo: String) -> Bool {
        guard let pem = LgTv.shared.pem(text: pemText), let klic = odemknout(pem, heslo: heslo) else { return false }
        return (try? Insecure.RSA.PrivateKey(sshRsa: klic)) != nil
    }

    // MARK: SSH

    /// Verze ReCaptionu v TV; nil = ReCaption tam není.
    private func nainstalovanaVerze(_ ssh: SSHClient) async throws -> String? {
        let sftp = try await ssh.openSFTP()
        defer { Task { try? await sftp.close() } }
        let obsah: ByteBuffer
        do {
            obsah = try await sftp.withFile(filePath: LgTv.shared.appinfoCesta, flags: .read) { try await $0.readAll() }
        } catch let s as SFTPMessage.Status where s.errorCode == .noSuchFile {
            return nil
        }
        guard obsah.readableBytes <= 16384 else { throw LgChyba(kod: "verify") }
        let text = String(decoding: obsah.getBytes(at: obsah.readerIndex, length: obsah.readableBytes) ?? [], as: UTF8.self)
        let v = LgTv.shared.nainstalovanaVerze(appinfo: text)
        guard v.ok else { throw LgChyba(kod: v.chyba) }
        return v.hodnota
    }

    private func nainstalovat(_ ssh: SSHClient, balicek: Data, verze: String, step: (String) throws -> Void) async throws {
        try step("upload")
        let cesta = LgTv.shared.docasnaSlozka + "/recaption-" + UUID().uuidString.lowercased() + ".ipk"
        guard let prikaz = LgTv.shared.prikazInstalace(cesta: cesta) else { throw LgChyba(kod: "install") }
        let sftp = try await ssh.openSFTP()
        var pozadano = false
        var potvrzeno = false
        do {
            try? await sftp.createDirectory(atPath: LgTv.shared.docasnaSlozka)
            let bajty = [UInt8](balicek)
            try await sftp.withFile(filePath: cesta, flags: [.write, .create, .truncate]) { f in
                try await f.write(ByteBuffer(bytes: bajty))
            }
            try kontrola()
            let kopie = try await sftp.withFile(filePath: cesta, flags: .read) { try await $0.readAll() }
            guard kopie.readableBytes == bajty.count,
                  kopie.getBytes(at: kopie.readerIndex, length: kopie.readableBytes) == bajty else { throw LgChyba(kod: "transfer") }
            try step("install")
            pozadano = true
            // Jen pevné id a námi vytvořená cesta – nic, co by zadal hráč (hlídá LgTv.prikazInstalace).
            try await luna(ssh, prikaz) { radek in
                let u = LgTv.shared.udalostInstalace(radek: radek)
                if !u.ok {
                    if !u.podrobnost.isEmpty { Zaznam.pis("LG|instalace: " + u.podrobnost) }
                    throw LgChyba(kod: u.chyba, podrobnost: u.podrobnost)
                }
                return u.hodnota == "1"
            }
            potvrzeno = true
            try step("verify")
            guard try await nainstalovanaVerze(ssh) == verze else { throw LgChyba(kod: "verify") }
        } catch {
            // Jen náš dočasný soubor; když instalace běží dál (přerušené čekání), TV ho ještě čte.
            if !pozadano || potvrzeno { try? await sftp.remove(at: cesta) }
            try? await sftp.close()
            throw error
        }
        try? await sftp.remove(at: cesta)
        try? await sftp.close()
    }

    private func spustitVTv(_ ssh: SSHClient) async -> Bool {
        do {
            try await luna(ssh, LgTv.shared.prikazSpusteni()) { radek in
                switch LgTv.shared.spusteni(radek: radek) {
                case 1: return true
                case -1: throw LgChyba(kod: "verify")
                default: return false
                }
            }
            return true
        } catch {
            return false
        }
    }

    /// luna-send-pub v TV: řádky výstupu jdou do [hotovo], dokud nevrátí true. Vstup příkazu zůstává otevřený
    /// (u -i drží odběr událostí instalace); kanál se zavře se spojením.
    private func luna(_ ssh: SSHClient, _ prikaz: String, hotovo: (String) throws -> Bool) async throws {
        let proud = try await ssh.executeCommandStream(prikaz)
        var radek: [UInt8] = []
        var celkem = 0
        for try await kus in proud {
            try kontrola()
            guard case .stdout(let buf) = kus else { continue }
            let bajty = buf.getBytes(at: buf.readerIndex, length: buf.readableBytes) ?? []
            celkem += bajty.count
            if celkem > 65536 { throw LgChyba(kod: "install") }
            for b in bajty {
                if b == 10 {
                    let s = String(decoding: radek, as: UTF8.self)
                    radek.removeAll()
                    if !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, try hotovo(s) { return }
                } else {
                    radek.append(b)
                }
            }
        }
        let s = String(decoding: radek, as: UTF8.self)
        if !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, try hotovo(s) { return }
        throw LgChyba(kod: "install")
    }
}

/// Čte odpověď Key Serveru do konce (nejvýš 24 kB) a pokračování dokončí jen jednou (odpověď, chyba nebo vypršení).
private final class LgCteniKlice: @unchecked Sendable {
    private let zamek = NSLock()
    private var hotovo = false
    private var prijato = Data()
    private let spojeni: NWConnection
    private let vysledek: (Data?) -> Void

    init(_ spojeni: NWConnection, _ vysledek: @escaping (Data?) -> Void) {
        self.spojeni = spojeni
        self.vysledek = vysledek
    }

    func cti() {
        spojeni.receive(minimumIncompleteLength: 1, maximumLength: 8192) { [self] data, _, konec, chyba in
            zamek.lock()
            if let data { prijato.append(data) }
            let velikost = prijato.count
            let vse = prijato
            zamek.unlock()
            if velikost > 24576 { dokoncit(nil); return }
            if konec { dokoncit(vse); return }
            if chyba != nil { dokoncit(nil); return }
            cti()
        }
    }

    func dokoncit(_ v: Data?) {
        zamek.lock()
        guard !hotovo else { zamek.unlock(); return }
        hotovo = true
        zamek.unlock()
        vysledek(v)
    }
}

// MARK: obrazovka

@MainActor
final class LgNahraniModel: ObservableObject {
    @Published var ip = LgUlozeni.posledniIp
    @Published var passphrase = ""
    @Published var bezi = false
    /// Krok, který právě běží (lg_p_<krok>); prázdné = nic neběží.
    @Published var krok = ""
    @Published var hotovo = ""
    @Published var chyba = ""
    /// Na adrese je jiná TV než minule – nabídnout „Spárovat znovu“ (jen s Passphrase).
    @Published var jinaTv = false
    /// TV nalezené v síti (LG i Samsung) a jestli se právě hledá (LgHledani – projití adres sítě).
    @Published var nalezene: [LgHledani.Tv] = []
    @Published var hleda = false
    @Published var hledano = false
    /// Co se ví o TV LG na zadané adrese (každé 3 s, jen když je stránka vidět) – kroky se podle toho samy odškrtnou.
    @Published var stav = LgHledani.StavLg()
    /// Po prvním úspěšném nahrání jednou nabídnout prodlužování vývojářského režimu.
    @Published var nabidnoutProdlouzeni = false
    /// Adresa a Passphrase přečtené kamerou – porovnat s TV (km_filled).
    @Published var zKamery = false

    private var hlidani: Task<Void, Never>?

    private var instalator: LgInstalator?
    private var ukol: Task<Void, Never>?

    /// Jen podle otisku v UserDefaults (levné při každém překreslení); klíč v Keychain se ověří až při nahrání.
    var sparovano: Bool { !LgUlozeni.otisk(ip.trimmingCharacters(in: .whitespaces)).isEmpty }

    func nahrat(znovu: Bool = false) {
        guard !bezi else { return }
        let inst = LgInstalator()
        instalator = inst
        bezi = true; chyba = ""; hotovo = ""; jinaTv = false; krok = ""
        let ip = self.ip, pass = self.passphrase
        Zaznam.pis("LG|nahrání do TV" + (znovu ? " (spárovat znovu)" : ""))
        ukol = Task.detached(priority: .userInitiated) { [model = self] in
            do {
                let r = try await inst.spustit(ipText: ip, passphrase: pass, znovu: znovu) { k in
                    Task { @MainActor in model.krok = k }
                }
                Zaznam.pis("LG|hotovo \(r.akce) \(r.verze) spuštěno=\(r.spusteno)")
                await model.dokonceno(r)
            } catch {
                let e = error as? LgChyba ?? LgChyba(kod: "verify")
                Zaznam.pis("LG|chyba \(e.kod)")
                await model.selhalo(e)
            }
        }
    }

    func zrusit() {
        instalator?.zrusit()
        ukol?.cancel()
    }

    /// Krok přípravy na řadě (LgSetup): find_tv, dev_mode, key_server, passphrase, ready.
    var krokPripravy: String {
        LgPomoc.shared.krok(tvNalezena: stav.nalezena, devMode: stav.devMode, keyServer: stav.keyServer,
                            sparovano: sparovano, passphrase: passphrase)
    }

    /// Projít síť (jednou při otevření a tlačítkem ⟳ Hledat znovu). Jediná TV LG a prázdná adresa = vyplní se sama.
    func hledat() {
        guard !hleda else { return }
        hleda = true
        Task {
            let tv = await LgHledani.najdi()
            nalezene = tv
            hleda = false; hledano = true
            let lg = tv.filter { $0.druh == .lg }
            if ip.trimmingCharacters(in: .whitespaces).isEmpty, lg.count == 1 { ip = lg[0].ip }
            Zaznam.pis("LG|hledání v síti: LG \(lg.count), Samsung \(tv.count - lg.count)")
        }
    }

    /// Stav TV na zadané adrese každé 3 s, dokud je stránka vidět (a nic se nenahrává).
    func hlidat() {
        hlidani?.cancel()
        hlidani = Task { [weak self] in
            while !Task.isCancelled {
                guard let self else { return }
                let a = LgTv.shared.adresa(text: self.ip)
                if !self.bezi {
                    var s = LgHledani.StavLg()
                    if a.ok { s = await LgHledani.stavLg(a.hodnota) }
                    if !Task.isCancelled { self.stav = s }
                }
                try? await Task.sleep(nanoseconds: 3_000_000_000)
            }
        }
    }

    func prestatHlidat() { hlidani?.cancel(); hlidani = nil }

    private func dokonceno(_ r: LgInstalator.Vysledek) {
        bezi = false; krok = ""; passphrase = ""
        let klic: String
        switch r.akce {
        case "INSTALL": klic = "lg_r_install"
        case "UPDATE": klic = "lg_r_update"
        case "LAUNCH": klic = "lg_r_same"
        default: klic = "lg_r_newer"
        }
        hotovo = Texty.t(klic).replacingOccurrences(of: "%s", with: r.verze) + "\n" +
            Texty.t(r.spusteno ? "lg_r_launched" : "lg_r_nolaunch")
        zKamery = false
        if !LgRezim.nabidnuto { LgRezim.nabidnuto = true; nabidnoutProdlouzeni = true }
        LgRezim.shared.zjistit(rucne: true)
    }

    private func selhalo(_ e: LgChyba) {
        bezi = false; krok = ""
        jinaTv = e.kod == "host_changed"
        // balíček se na iPhonu stahuje (Android ho má v APK) – vlastní text
        let text = e.kod == "package" ? Texty.t("lgi_e_stazeni") : Texty.t("lg_e_" + e.kod)
        chyba = e.podrobnost.isEmpty ? text : text + "\n" + e.podrobnost
    }
}

struct LgNahraniScreen: View {
    @StateObject private var model = LgNahraniModel()
    @ObservedObject private var rezim = LgRezim.shared

    private let kroky = LgTv.shared.kroky()
    /// Kroky přípravy v seznamu (bez „ready“) a jejich texty (lg_s_<…>, návod lg_s_<…>_how) jako na Androidu.
    private let pripravy: [(String, String)] = [("find_tv", "lg_s_find"), ("dev_mode", "lg_s_dev"),
                                                 ("key_server", "lg_s_key"), ("passphrase", "lg_s_pass")]

    var body: some View {
        Form {
            // chyba a výsledek nahoře (zásady vzhledu), ne pod políčky
            if !model.chyba.isEmpty {
                Section {
                    Text(model.chyba).foregroundColor(.red)
                    if model.jinaTv {
                        Button(Texty.t("lg_repair")) { model.nahrat(znovu: true) }
                            .disabled(model.passphrase.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                }
            }
            if !model.hotovo.isEmpty {
                Section { Text(model.hotovo).foregroundColor(.green) }
            }

            if !model.bezi { nalezeneSekce }

            Section {
                HStack {
                    TextField(Texty.t("lg_ip_hint"), text: $model.ip)
                        .keyboardType(.decimalPad)
                        .disabled(model.bezi)
                        // česká číselná klávesnice má čárku místo tečky (IpField na Androidu)
                        .onChange(of: model.ip) { v in
                            let o = v.replacingOccurrences(of: ",", with: ".").replacingOccurrences(of: " ", with: "")
                            if o != v { model.ip = o }
                        }
                    // stav hned vedle políčka (addrStatus na Androidu)
                    if let s = stavAdresy {
                        Text(s.0).font(.footnote).foregroundColor(s.1)
                    }
                }
                if !model.bezi {
                    KameraTlacitko(rezim: .lg) { v in
                        if !v.ip.isEmpty { model.ip = v.ip }
                        if !v.passphrase.isEmpty { model.passphrase = v.passphrase }
                        model.zKamery = true
                    }
                }
            } header: {
                Text(Texty.t("lg_ip"))
            } footer: {
                if model.zKamery { Text(Texty.t("km_filled")) }
            }

            Section {
                TextField(Texty.t("lg_pass_hint"), text: $model.passphrase)
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
                    .textContentType(.oneTimeCode)
                    .disabled(model.bezi)
            } header: {
                Text(Texty.t("lg_pass"))
            } footer: {
                if model.sparovano { Text(Texty.t("lg_pass_paired")) }
            }

            // kroky přípravy, které se samy odškrtávají (LgSetup) – u spárované a připravené TV zbytečné
            if !model.bezi, !(model.sparovano && model.krokPripravy == "ready") { pripravaSekce }

            Section {
                if model.bezi {
                    Button(Texty.t("lg_cancel"), role: .destructive) { model.zrusit() }
                } else {
                    Button(Texty.t("lg_go")) { model.nahrat() }
                        .disabled(model.ip.trimmingCharacters(in: .whitespaces).isEmpty ||
                                  (model.passphrase.trimmingCharacters(in: .whitespaces).isEmpty && !model.sparovano))
                        .accessibilityIdentifier("lg_nahrat")
                }
            } header: {
                // jedna věta, co je na řadě (nextLine na Androidu)
                if !model.bezi { Text(Texty.t("lg_next_" + model.krokPripravy)).textCase(nil) }
            } footer: {
                if model.bezi { Text(Texty.t("lg_run_hint")) }
            }

            // průběh po krocích ✔ / ➜ / ○ (jako phaseList na Androidu)
            if model.bezi {
                Section {
                    let aktualni = kroky.firstIndex(of: model.krok) ?? -1
                    ForEach(Array(kroky.enumerated()), id: \.offset) { i, k in
                        HStack(spacing: 10) {
                            Text(i < aktualni ? "✔" : (i == aktualni ? "➜" : "○"))
                                .foregroundColor(i < aktualni ? .green : (i == aktualni ? .yellow : .secondary))
                                .frame(width: 20)
                            Text(Texty.t("lg_p_" + k))
                                .foregroundColor(i <= aktualni ? .primary : .secondary)
                        }
                        if i == aktualni {
                            ProgressView().progressViewStyle(.linear).tint(.yellow.opacity(0.5))
                        }
                    }
                }
            }

            // zbývající dny vývojářského režimu a prodlužování (výchozí vypnuto) – jen když je klíč relace z TV
            if rezim.maRelaci {
                Section(Texty.t("lg_dev_h")) {
                    HStack {
                        Text(rezim.text).foregroundColor(rezim.brzy ? .orange : .primary)
                        if rezim.zjistuje { Spacer(); ProgressView() }
                    }
                    if rezim.brzy { Text(Texty.t("lg_dev_warn")).font(.footnote).foregroundColor(.orange) }
                    Toggle(Texty.t("lg_renew"), isOn: Binding(get: { LgRezim.prodluzovat },
                                                              set: { LgRezim.prodluzovat = $0; rezim.objectWillChange.send()
                                                                     if $0 { rezim.prodlouzitKdyzTreba() } }))
                    if LgRezim.prodluzovat, rezim.prodlouzeniSelhalo {
                        Text(Texty.t("lg_renew_fail")).font(.footnote).foregroundColor(.orange)
                    }
                }
            }
        }
        .navigationTitle(Texty.t("lg_title"))
        .alert(Texty.t("lg_renew_ask"), isPresented: $model.nabidnoutProdlouzeni) {
            Button(Texty.t("lg_renew_yes")) { LgRezim.prodluzovat = true; rezim.prodlouzitKdyzTreba() }
            Button(Texty.t("lg_renew_no"), role: .cancel) {}
        } message: {
            Text(Texty.t("lg_renew_short"))
        }
        .onAppear {
            if !model.hledano { model.hledat() }
            model.hlidat()
            rezim.zjistit()
        }
        .onDisappear {
            model.prestatHlidat()
            if model.bezi { model.zrusit() }
        }
    }

    /// Seznam TV v síti se stavem; TV LG klepnutím vyplní adresu, Samsung jen pro informaci (nahrání do Samsungu je přes Android).
    @ViewBuilder private var nalezeneSekce: some View {
        Section(Texty.t("lg_s_found")) {
            ForEach(model.nalezene) { tv in
                if tv.druh == .lg {
                    Button { model.ip = tv.ip } label: {
                        HStack {
                            Text("LG · " + tv.ip).foregroundColor(.primary)
                            Spacer()
                            let s = stavLg(devMode: tv.devMode, keyServer: tv.keyServer, ip: tv.ip)
                            Text(s.0).font(.footnote).foregroundColor(s.1)
                            if model.ip.trimmingCharacters(in: .whitespaces) == tv.ip {
                                Image(systemName: "checkmark").foregroundColor(.green)
                            }
                        }
                    }
                } else {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Samsung " + tv.nazev + " · " + tv.ip).foregroundColor(.secondary)
                        if !tv.stavKlic.isEmpty {
                            Text(Texty.t(tv.stavKlic)).font(.footnote).foregroundColor(.secondary)
                        }
                    }
                }
            }
            if model.hleda {
                HStack(spacing: 10) { ProgressView(); Text(Texty.t("lg_found_wait")).foregroundColor(.secondary) }
            } else {
                if model.hledano, !model.nalezene.contains(where: { $0.druh == .lg }) {
                    Text(Texty.t("lg_wait_tv")).foregroundColor(.orange)
                }
                Button("⟳ " + Texty.t("lg_search_again")) { model.hledat() }
                    .accessibilityIdentifier("lg_hledat")
            }
        }
    }

    /// Kroky ✔ / ➜ / ○; rozepsaný je jen ten na řadě (u vývojářského režimu odkaz na účet vývojáře LG).
    @ViewBuilder private var pripravaSekce: some View {
        let poradi = LgPomoc.shared.kroky()
        let naRade = poradi.firstIndex(of: model.krokPripravy) ?? 0
        Section {
            ForEach(Array(pripravy.enumerated()), id: \.offset) { _, k in
                let i = poradi.firstIndex(of: k.0) ?? 0
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 10) {
                        Text(i < naRade ? "✔" : (i == naRade ? "➜" : "○"))
                            .foregroundColor(i < naRade ? .green : (i == naRade ? .yellow : .secondary))
                            .frame(width: 20)
                        Text(Texty.t(k.1)).foregroundColor(i <= naRade ? .primary : .secondary)
                    }
                    if i == naRade {
                        Text(Texty.t(k.1 + "_how")).font(.footnote).foregroundColor(.secondary)
                        if k.0 == "find_tv" || k.0 == "dev_mode" {
                            ProgressView().progressViewStyle(.linear).tint(.yellow.opacity(0.5))
                        }
                        if k.0 == "dev_mode", let url = URL(string: LgPomoc.shared.uctLg) {
                            Link(Texty.t("lg_s_account"), destination: url)
                        }
                    }
                }
            }
        } header: {
            Text(Texty.t("lg_steps_h")).textCase(nil)
        }
    }

    /// Stav vedle políčka adresy podle zkoušky portů každé 3 s; neplatná / prázdná adresa = nic.
    private var stavAdresy: (String, Color)? {
        guard LgTv.shared.adresa(text: model.ip).ok else { return nil }
        if !model.stav.nalezena { return (Texty.t("lg_found_off"), .orange) }
        return stavLg(devMode: model.stav.devMode, keyServer: model.stav.keyServer, ip: model.ip.trimmingCharacters(in: .whitespaces))
    }

    private func stavLg(devMode: Bool, keyServer: Bool, ip: String) -> (String, Color) {
        if !devMode { return (Texty.t("lg_found_nodev"), .orange) }
        if !keyServer && LgUlozeni.otisk(ip).isEmpty { return (Texty.t("lg_found_nokey"), .orange) }
        return (Texty.t("lg_found_ready"), .green)
    }
}

/// Čtení balíčku .ipk (ar s control.tar.gz a data.tar.gz) – jen co potřebuje kontrola id a verze. gzip přes framework
/// Compression (deflate bez hlavičky), tar ručně (512bajtové hlavičky). Nic nezapisuje.
enum LgIpkCteni {
    /// Soubor [cesta] z člena [clen] archivu ar (gzip + tar); nil = nenalezeno / poškozené.
    static func soubor(_ ipk: Data, clen: String, cesta: String) -> Data? {
        guard let gz = arClen(ipk, clen), let tar = gunzip(gz) else { return nil }
        return tarSoubor(tar, cesta)
    }

    private static func arClen(_ d: Data, _ jmeno: String) -> Data? {
        let b = [UInt8](d)
        var i = 8
        while i + 60 <= b.count {
            let nazev = String(decoding: b[i..<i + 16], as: UTF8.self).trimmingCharacters(in: .whitespaces).replacingOccurrences(of: "/", with: "")
            guard let velikost = Int(String(decoding: b[i + 48..<i + 58], as: UTF8.self).trimmingCharacters(in: .whitespaces)),
                  velikost >= 0, i + 60 + velikost <= b.count else { return nil }
            if nazev == jmeno { return Data(b[i + 60..<i + 60 + velikost]) }
            i += 60 + velikost + (velikost % 2)
        }
        return nil
    }

    private static func gunzip(_ d: Data) -> Data? {
        let b = [UInt8](d)
        guard b.count > 18, b[0] == 0x1f, b[1] == 0x8b, b[2] == 8 else { return nil }
        let flg = b[3]
        var i = 10
        if flg & 4 != 0 { guard i + 2 <= b.count else { return nil }; i += 2 + Int(b[i]) + Int(b[i + 1]) << 8 }
        if flg & 8 != 0 { while i < b.count, b[i] != 0 { i += 1 }; i += 1 }
        if flg & 16 != 0 { while i < b.count, b[i] != 0 { i += 1 }; i += 1 }
        if flg & 2 != 0 { i += 2 }
        guard i < b.count - 8 else { return nil }
        let n = b.count
        let velikost = Int(b[n - 4]) | Int(b[n - 3]) << 8 | Int(b[n - 2]) << 16 | Int(b[n - 1]) << 24
        guard velikost > 0, velikost <= 32 * 1024 * 1024 else { return nil }
        let vstup = Array(b[i..<(n - 8)])
        var vystup = [UInt8](repeating: 0, count: velikost)
        let hotovo = vstup.withUnsafeBufferPointer { src in
            vystup.withUnsafeMutableBufferPointer { dst in
                compression_decode_buffer(dst.baseAddress!, velikost, src.baseAddress!, src.count, nil, COMPRESSION_ZLIB)
            }
        }
        return hotovo == velikost ? Data(vystup) : nil
    }

    private static func tarSoubor(_ d: Data, _ cesta: String) -> Data? {
        let b = [UInt8](d)
        var i = 0
        let hledej = cesta.hasPrefix("./") ? String(cesta.dropFirst(2)) : cesta
        while i + 512 <= b.count {
            let hlavicka = b[i..<i + 512]
            if hlavicka.allSatisfy({ $0 == 0 }) { return nil }
            func text(_ od: Int, _ delka: Int) -> String {
                let kus = b[i + od..<i + od + delka]
                let konec = kus.firstIndex(of: 0) ?? kus.endIndex
                return String(decoding: kus[kus.startIndex..<konec], as: UTF8.self)
            }
            var jmeno = text(0, 100)
            let prefix = text(345, 155)
            if !prefix.isEmpty { jmeno = prefix + "/" + jmeno }
            if jmeno.hasPrefix("./") { jmeno = String(jmeno.dropFirst(2)) }
            guard let velikost = Int(text(124, 12).trimmingCharacters(in: .whitespaces), radix: 8), i + 512 + velikost <= b.count else { return nil }
            if jmeno == hledej { return Data(b[i + 512..<i + 512 + velikost]) }
            i += 512 + ((velikost + 511) / 512) * 512
        }
        return nil
    }
}

