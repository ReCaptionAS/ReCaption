import XCTest
import Security
@testable import ReCaption

/// Protokol ADB z iPhonu (AdbProtokol.swift): rámce, klíč adbkey.pub, podpis tokenu a celý rozhovor s předstíranou TV.
final class AdbProtokolTests: XCTestCase {
    // klíč RSA 2048 vyrobený Javou a adbkey.pub spočtený java.math.BigInteger (stejný vektor jako ios/jadro AtvTvTest)
    private let modul = "93445b9782f6e0aad4061f490f17c155519734516b07d1cb339dbeab7c7a249a8c3b98a19b94f06a12d3fc4db183e25ac68995592813a6c04a255ff1a3e52dad9821cd05b36a9428081b64d5a9b9d81ec08ce5be0d6cc04ce2818375e2b9a3b9550e4ce7c7d31c4f498d015d7eedd9a8a8c6953d36acf0fc05589a29cafb0c8c5ae78b5c89c5d892fb50b3512378c4a51813dcf370d191a6c3fd636ac5bbf0e1e744b4d24959305ad0e2415dd8f1214057287ecfb5022d1b2c7e6242f2864db47a3397549c936f5c0b83095d5c9f0a909312a2c33f85c9e6f6c18a8ce38503d5a9127f9b046d4ba7434f46e4eb5b9a4653144fd56f1f9ca33685ba3f94071cc7"
    private let klic = "QAAAAAkbkUnHHAeUP7qFNqOcH2/VTxRTRppb6+RGT0OnS20Em38SqdUDheOMisH25smFP8OiEpOQCp9cXQmDC1xvk5xUlzN6tE2G8kJifiwbLQK1z34oV0Ah8dhdQeLQWjBZSdK0ROfh8LvFamP9w6aR0XDz3BMYpcR4I1GzUPuS2MWJXIvnWowM+8opmlgF/PCsNj2Vxqio2e1+XQGNSU8c08fnTA5VuaO54nWDgeJMwGwNvuWMwB7YuanVZBsIKJRqswXNIZitLeWj8V8lSsCmEyhZlYnGWuKDsU380xJq8JSboZg7jJokenyrvp0zy9EHa1E0l1FVwRcPSR8G1Krg9oKXW0ST4l6naRyxbuGxCd/syhGIoxfbbr4c4uU2DXu8cOgTwC2oGmuIM3mo7fK+SDVk7P/nrry/cN0nZtYQBaVw2j8C0ZOHOzmdJHfbhHPf+xdOSWOi8ZY5JL5DhdpW2kUSjrGeLVuUT+z+gBqc7U/gltJKDcXOL8K+q/2N/A7vaWLzxuGF9bW4M5+9CuYVL1sLYjfIsT7eVT5OYod3QyAQs9OkURZeyJ5hTsl1iLaa2Bv8u4aGKjbgjR+JJRqENDqpGgWPBy1CbSspxYbHa8W1PP953nrkQ7UTqNAX7fHgldYa/UwxN193njGW7bMCE2O4k78dr86XWnOu9lJ4qMmA5ZvwewEAAQA="

    // MARK: rámce

    func testRamecCnxn() {
        let z = AdbZprava(prikaz: AdbPrikaz.cnxn, arg0: AdbZprava.verze, arg1: 4096, data: AdbZprava.sNulou("host::"))
        let b = [UInt8](z.bajty())
        XCTAssertEqual(b.count, 24 + 7)
        XCTAssertEqual(Array(b[0..<4]), Array("CNXN".utf8))
        XCTAssertEqual(Array(b[4..<8]), [0x01, 0x00, 0x00, 0x01])        // verze 0x01000001 little-endian
        XCTAssertEqual(Array(b[8..<12]), [0x00, 0x10, 0x00, 0x00])       // 4096
        XCTAssertEqual(Array(b[12..<16]), [7, 0, 0, 0])                  // délka dat
        let soucet = UInt32(Array("host::".utf8).reduce(0) { $0 + Int($1) })
        XCTAssertEqual(AdbZprava.soucet(z.data), soucet)
        XCTAssertEqual(Array(b[16..<20]), [UInt8(soucet & 0xff), UInt8(soucet >> 8 & 0xff), 0, 0])
        XCTAssertEqual(Array(b[20..<24]), Array("CNXN".utf8).map { $0 ^ 0xff })   // příkaz XOR 0xffffffff
        XCTAssertEqual(Array(b[24...]), Array("host::".utf8) + [0])
    }

    func testHlavickaTamAZpet() {
        let z = AdbZprava(prikaz: AdbPrikaz.wrte, arg0: 7, arg1: 99, data: Data([1, 2, 3]))
        let d = z.bajty()
        let h = AdbZprava.hlavicka(d.prefix(24))
        XCTAssertEqual(h?.zprava.prikaz, AdbPrikaz.wrte)
        XCTAssertEqual(h?.zprava.arg0, 7)
        XCTAssertEqual(h?.zprava.arg1, 99)
        XCTAssertEqual(h?.delka, 3)
        XCTAssertEqual(h?.soucet, 6)
        // špatná kontrola příkazu (nejde o ADB) a moc dat
        var zla = [UInt8](d.prefix(24)); zla[20] ^= 1
        XCTAssertNil(AdbZprava.hlavicka(Data(zla)))
        var velka = [UInt8](d.prefix(24)); velka[15] = 0x7f
        XCTAssertNil(AdbZprava.hlavicka(Data(velka)))
        XCTAssertNil(AdbZprava.hlavicka(Data(repeating: 0, count: 10)))
        XCTAssertEqual(AdbZprava(prikaz: 0, arg0: 0, arg1: 0, data: Data("device::x\0".utf8)).text, "device::x")
    }

    // MARK: klíč a podpis

    /// DER RSAPublicKey (PKCS#1) z modulu a exponentu – jak ho vydá Keychain.
    private func der(modul: [UInt8], exponent: [UInt8]) -> Data {
        func delka(_ n: Int) -> [UInt8] { n < 0x80 ? [UInt8(n)] : (n < 0x100 ? [0x81, UInt8(n)] : [0x82, UInt8(n >> 8), UInt8(n & 0xff)]) }
        func cislo(_ v: [UInt8]) -> [UInt8] { let w = (v.first ?? 0) >= 0x80 ? [0] + v : v; return [0x02] + delka(w.count) + w }
        let telo = cislo(modul) + cislo(exponent)
        return Data([0x30] + delka(telo.count) + telo)
    }

    private func bajty(hex: String) -> [UInt8] {
        var out: [UInt8] = []
        var i = hex.startIndex
        while i < hex.endIndex {
            let j = hex.index(i, offsetBy: 2)
            out.append(UInt8(hex[i..<j], radix: 16)!)
            i = j
        }
        return out
    }

    func testVerejnyKlicJakoAdbkeyPub() {
        let d = der(modul: bajty(hex: modul), exponent: [0x01, 0x00, 0x01])
        let r = AdbKlic.rsaVerejny(der: d)
        XCTAssertEqual(r?.modul.count, 256)
        XCTAssertEqual(r?.exponent, 65537)
        XCTAssertEqual(AdbKlic.adbkey(der: d, jmeno: "ReCaption"), klic + " ReCaption")
        // jiná délka než 2048 bitů ADB nebere
        XCTAssertEqual(AdbKlic.adbkey(der: der(modul: [0xc5, 0x01], exponent: [3])), "")
        XCTAssertNil(AdbKlic.rsaVerejny(der: Data([0x31, 0x00])))
    }

    private func klicVPameti() throws -> SecKey {
        let a: [String: Any] = [kSecAttrKeyType as String: kSecAttrKeyTypeRSA, kSecAttrKeySizeInBits as String: 2048]
        var e: Unmanaged<CFError>?
        guard let k = SecKeyCreateRandomKey(a as CFDictionary, &e) else { throw e!.takeRetainedValue() }
        return k
    }

    func testPodpisTokenuJakoAdbd() throws {
        let k = try klicVPameti()
        let token = Data((0..<20).map { UInt8($0 * 7 & 0xff) })
        let podpis = try AdbKlic.podepis(token, klicem: k)
        XCTAssertEqual(podpis.count, 256)
        let pub = SecKeyCopyPublicKey(k)!
        XCTAssertTrue(SecKeyVerifySignature(pub, .rsaSignatureDigestPKCS1v15SHA1, token as CFData, podpis as CFData, nil))
        // adbd: RSA_verify(NID_sha1, token…) – po odšifrování blok 00 01 FF… 00 DigestInfo(SHA-1) token
        var e: Unmanaged<CFError>?
        let blok = [UInt8](SecKeyCreateEncryptedData(pub, .rsaEncryptionRaw, podpis as CFData, &e)! as Data)
        XCTAssertEqual(Array(blok.prefix(2)), [0x00, 0x01])
        let digestInfo: [UInt8] = [0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14]
        XCTAssertEqual(Array(blok.suffix(35)), digestInfo + [UInt8](token))
        XCTAssertEqual(blok[blok.count - 36], 0x00)
        // a veřejný klíč z Keychain jde převést na adbkey.pub (Swift → společná logika)
        let pk = AdbKlic.verejny(k)
        XCTAssertTrue(pk.hasSuffix(" " + AdbKlic.jmeno), pk)
        XCTAssertEqual(Data(base64Encoded: String(pk.split(separator: " ")[0]))?.count, 524)
    }

    // MARK: rozhovor s předstíranou TV

    func testPrvniSpojeniPovolitShellAInstalace() async throws {
        let k = try klicVPameti()
        let tv = PredstiranaTv(maxData: 4096)
        let adb = AdbKlient(kanal: tv)
        var dotazy = 0
        try await adb.pripojit(klic: k, verejny: AdbKlic.verejny(k)) { dotazy += 1 }
        XCTAssertEqual(dotazy, 1, "neznámý klíč = TV se ptá hráče")
        XCTAssertEqual(tv.podpisu, 1)
        XCTAssertTrue(tv.klicPrijat.hasSuffix(" " + AdbKlic.jmeno))
        XCTAssertEqual(adb.maxData, 4096)
        XCTAssertEqual(adb.banner, "device::ro.product.model=ZkousKaTV;")

        let dump = try await adb.shell("dumpsys package cz.recaption")
        XCTAssertEqual(dump, "vystup: dumpsys package cz.recaption")
        XCTAssertEqual(tv.sluzby.last, "shell:dumpsys package cz.recaption")

        let apk = Data((0..<20_000).map { UInt8($0 % 251) })
        var podily: [Double] = []
        let odpoved = try await adb.exec("cmd package install -r -S \(apk.count)", vstup: AdbVstup(data: apk)) { podily.append($0) }
        XCTAssertEqual(odpoved, "Success\n")
        XCTAssertEqual(tv.prijato, apk)
        XCTAssertTrue(tv.kusy.allSatisfy { $0 <= 4096 }, "\(tv.kusy)")
        XCTAssertEqual(podily.last, 1)
        XCTAssertEqual(tv.sluzby.last, "exec:cmd package install -r -S 20000")
        XCTAssertEqual(tv.otevrenoNaKonci, 0, "každý proud se zavřel")
    }

    func testZnamyKlicBezDotazu() async throws {
        let k = try klicVPameti()
        let tv = PredstiranaTv(maxData: 262_144)
        tv.znamyKlic = k
        let adb = AdbKlient(kanal: tv)
        var dotazy = 0
        try await adb.pripojit(klic: k, verejny: AdbKlic.verejny(k)) { dotazy += 1 }
        XCTAssertEqual(dotazy, 0)
        XCTAssertEqual(tv.klicPrijat, "")
        XCTAssertEqual(adb.maxData, 262_144)
    }

    func testTvChceTlsNeboOdmitne() async throws {
        let k = try klicVPameti()
        let tls = PredstiranaTv(maxData: 4096)
        tls.tls = true
        do { try await AdbKlient(kanal: tls).pripojit(klic: k, verejny: "x") {}; XCTFail() } catch let e as AdbChyba { XCTAssertEqual(e, .tls) }

        let ne = PredstiranaTv(maxData: 4096)
        ne.odmitnout = true
        do { try await AdbKlient(kanal: ne).pripojit(klic: k, verejny: "x") {}; XCTFail() } catch let e as AdbChyba { XCTAssertEqual(e, .odmitnuto) }

        let neAdb = PredstiranaTv(maxData: 4096)
        neAdb.smeti = true
        do { try await AdbKlient(kanal: neAdb).pripojit(klic: k, verejny: "x") {}; XCTFail() } catch let e as AdbChyba { XCTAssertEqual(e, .neniAdb) }
    }

    func testOdmitnutyProud() async throws {
        let k = try klicVPameti()
        let tv = PredstiranaTv(maxData: 4096)
        tv.znamyKlic = k
        let adb = AdbKlient(kanal: tv)
        try await adb.pripojit(klic: k, verejny: "") {}
        tv.odmitnoutProud = true
        do { _ = try await adb.shell("nic"); XCTFail() } catch let e as AdbChyba { XCTAssertEqual(e, .proudOdmitnut) }
    }

    func testApkZeSouboru() throws {
        let u = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".apk")
        defer { try? FileManager.default.removeItem(at: u) }
        try (Data([0x50, 0x4b, 0x03, 0x04]) + Data(repeating: 7, count: 1_200_000)).write(to: u)
        XCTAssertTrue(AtvInstalator.jeApk(u))
        let v = try AdbVstup(soubor: u)
        XCTAssertEqual(v.velikost, 1_200_004)
        var celkem = 0
        while let kus = try v.dalsi(65536) { celkem += kus.count; XCTAssertLessThanOrEqual(kus.count, 65536) }
        XCTAssertEqual(celkem, 1_200_004)
        try Data(repeating: 1, count: 2_000_000).write(to: u)
        XCTAssertFalse(AtvInstalator.jeApk(u), "není ZIP")
    }
}

/// Předstíraná Android TV (adbd): odpovídá hned na každou zprávu, odpovědi čekají ve frontě pro prijmi.
private final class PredstiranaTv: AdbKanal {
    let maxData: UInt32
    var znamyKlic: SecKey?
    var tls = false
    var odmitnout = false
    var smeti = false
    var odmitnoutProud = false

    private(set) var podpisu = 0
    private(set) var klicPrijat = ""
    private(set) var sluzby: [String] = []
    private(set) var prijato = Data()
    private(set) var kusy: [Int] = []

    private var kOdeslani = Data()
    private var odIphonu = Data()
    private var token = Data((0..<20).map { UInt8(255 - $0) })
    private var proudy: [UInt32: (iphone: UInt32, sluzba: String, ocekavano: Int)] = [:]
    private var dalsi: UInt32 = 100

    var otevrenoNaKonci: Int { proudy.count }

    init(maxData: UInt32) { self.maxData = maxData }

    private func odpovez(_ z: AdbZprava) { kOdeslani.append(z.bajty()) }

    func posli(_ d: Data) async throws {
        odIphonu.append(d)
        while odIphonu.count >= 24, let hh = AdbZprava.hlavicka(odIphonu.prefix(24)), odIphonu.count >= 24 + hh.delka {
            let delka = hh.delka
            var z = hh.zprava
            z.data = odIphonu.subdata(in: odIphonu.startIndex + 24..<odIphonu.startIndex + 24 + delka)
            odIphonu = odIphonu.subdata(in: odIphonu.startIndex + 24 + delka..<odIphonu.endIndex)
            zprava(z)
        }
    }

    private func zprava(_ z: AdbZprava) {
        switch z.prikaz {
        case AdbPrikaz.cnxn:
            if smeti { kOdeslani.append(Data(repeating: 0x41, count: 24)); return }
            if tls { odpovez(AdbZprava(prikaz: AdbPrikaz.stls, arg0: 0x0100_0000, arg1: 0)); return }
            odpovez(AdbZprava(prikaz: AdbPrikaz.auth, arg0: AdbPrikaz.authToken, arg1: 0, data: token))
        case AdbPrikaz.auth where z.arg0 == AdbPrikaz.authPodpis:
            podpisu += 1
            if let k = znamyKlic, let pub = SecKeyCopyPublicKey(k),
               SecKeyVerifySignature(pub, .rsaSignatureDigestPKCS1v15SHA1, token as CFData, z.data as CFData, nil) {
                pripojeno()
            } else {
                token = Data(token.reversed())
                odpovez(AdbZprava(prikaz: AdbPrikaz.auth, arg0: AdbPrikaz.authToken, arg1: 0, data: token))
            }
        case AdbPrikaz.auth where z.arg0 == AdbPrikaz.authKlic:
            klicPrijat = z.text
            if odmitnout {
                odpovez(AdbZprava(prikaz: AdbPrikaz.auth, arg0: AdbPrikaz.authToken, arg1: 0, data: token))
            } else {
                pripojeno()   // hráč v TV potvrdil „Povolit ladění?“
            }
        case AdbPrikaz.open:
            let sluzba = z.text
            sluzby.append(sluzba)
            if odmitnoutProud { odpovez(AdbZprava(prikaz: AdbPrikaz.clse, arg0: 0, arg1: z.arg0)); return }
            let moje = dalsi; dalsi += 1
            odpovez(AdbZprava(prikaz: AdbPrikaz.okay, arg0: moje, arg1: z.arg0))
            if sluzba.hasPrefix("shell:") {
                odpovez(AdbZprava(prikaz: AdbPrikaz.wrte, arg0: moje, arg1: z.arg0, data: Data("vystup: ".utf8)))
                odpovez(AdbZprava(prikaz: AdbPrikaz.wrte, arg0: moje, arg1: z.arg0, data: Data(sluzba.dropFirst(6).utf8)))
                odpovez(AdbZprava(prikaz: AdbPrikaz.clse, arg0: moje, arg1: z.arg0))
                proudy[moje] = (z.arg0, sluzba, -1)
            } else {
                let velikost = Int(sluzba.split(separator: " ").last ?? "") ?? 0
                proudy[moje] = (z.arg0, sluzba, velikost)
            }
        case AdbPrikaz.wrte:
            guard let p = proudy[z.arg1] else { return }
            kusy.append(z.data.count)
            prijato.append(z.data)
            odpovez(AdbZprava(prikaz: AdbPrikaz.okay, arg0: z.arg1, arg1: p.iphone))
            if prijato.count >= p.ocekavano {
                odpovez(AdbZprava(prikaz: AdbPrikaz.wrte, arg0: z.arg1, arg1: p.iphone, data: Data("Success\n".utf8)))
                odpovez(AdbZprava(prikaz: AdbPrikaz.clse, arg0: z.arg1, arg1: p.iphone))
            }
        case AdbPrikaz.clse:
            proudy[z.arg1] = nil
        default:
            break
        }
    }

    private func pripojeno() {
        odpovez(AdbZprava(prikaz: AdbPrikaz.cnxn, arg0: AdbZprava.verze, arg1: maxData,
                          data: Data("device::ro.product.model=ZkousKaTV;\0".utf8)))
    }

    func prijmi(_ n: Int, limit: TimeInterval) async throws -> Data {
        guard kOdeslani.count >= n else { throw AdbChyba.uzavreno }
        let d = kOdeslani.prefix(n)
        kOdeslani = kOdeslani.subdata(in: kOdeslani.startIndex + n..<kOdeslani.endIndex)
        return Data(d)
    }

    func zavri() {}
}
