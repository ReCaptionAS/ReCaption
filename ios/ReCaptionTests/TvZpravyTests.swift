import XCTest
@testable import ReCaption

final class TvZpravyTests: XCTestCase {
    func testZpravyMajiStejnyTvarJakoAndroid() {
        XCTAssertEqual(TvZpravy.vitej, "{\"typ\":\"vitej\"}")
        XCTAssertEqual(TvZpravy.ukaz(id: 3, text: "Ahoj"), "{\"typ\":\"ukaz\",\"id\":3,\"text\":\"Ahoj\"}")
        XCTAssertEqual(TvZpravy.skryj(id: 4), "{\"typ\":\"skryj\",\"id\":4}")
        // nepovinné pole vzhled (VzhledNastaveni.vzhled) – hotový objekt JSON za textem
        XCTAssertEqual(TvZpravy.ukaz(id: 5, text: "A", vzhled: "{\"pozadi\":60}"),
                       "{\"typ\":\"ukaz\",\"id\":5,\"text\":\"A\",\"vzhled\":{\"pozadi\":60}}")
        XCTAssertEqual(TvZpravy.ukaz(id: 6, text: "A", casti: "[{\"text\":\"A\"}]", vzhled: "{}"),
                       "{\"typ\":\"ukaz\",\"id\":6,\"text\":\"A\",\"casti\":[{\"text\":\"A\"}],\"vzhled\":{}}")
    }

    func testEscapovani() {
        XCTAssertEqual(TvZpravy.json("a\"b\\c\nd\te\u{1}"), "\"a\\\"b\\\\c\\nd\\te\\u0001\"")
        XCTAssertEqual(TvZpravy.json("Žluťoučký kůň ♪"), "\"Žluťoučký kůň ♪\"")
        // výsledek je platný JSON
        let z = TvZpravy.ukaz(id: 1, text: "Řekl: \"Jdeme!\"\nNina: Ok")
        let o = try? JSONSerialization.jsonObject(with: Data(z.utf8)) as? [String: Any]
        XCTAssertEqual(o?["text"] as? String, "Řekl: \"Jdeme!\"\nNina: Ok")
    }

    func testSchopnostiTv() {
        // stejný řádek jako Android (core/TvSchop.kt, TvSchopTest); adresa se skryje, cizí klíč se nevezme
        let r = TvZpravy.schopnosti("{\"typ\":\"schopnosti\",\"udaje\":{\"platforma\":\"webos\",\"tv\":\"OLED55B7\",\"jader\":4,\"wasm\":\"ne\",\"node\":\"v8.12.0 10.0.0.5\",\"heslo\":\"x\",\"js\":1234.0}}")
        XCTAssertEqual(r, "TVSCHOP|platforma=webos|tv=OLED55B7|jader=4|wasm=ne|js=1234|node=v8.12.0 •••")
        XCTAssertNil(TvZpravy.schopnosti("{\"typ\":\"zaznam\",\"radky\":[\"a\"]}"))
        // starší cesta: ohlášení zkoušku schopností nebere
        XCTAssertNil(TvZpravy.ohlaseni("{\"typ\":\"schopnosti\",\"udaje\":{}}"))
    }

    func testOhlaseniTv() {
        let o = TvZpravy.ohlaseni("{\"typ\":\"pripojeno\",\"televize\":\"LG OLED55B7\",\"aplikace\":\"ReCaption\",\"platforma\":\"webos\",\"verze\":\"1.5.38\",\"hdmi\":1}")
        XCTAssertEqual(o, TvZpravy.Ohlaseni(televize: "LG OLED55B7", platforma: "webos", verze: "1.5.38"))
        XCTAssertEqual(o?.nazev, "LG OLED55B7")
        XCTAssertEqual(TvZpravy.ohlaseni("{\"typ\":\"pripojeno\",\"platforma\":\"tizen\"}")?.nazev, "TV Samsung")
        XCTAssertNil(TvZpravy.ohlaseni("{\"typ\":\"hotovo\",\"id\":1}"))
        XCTAssertNil(TvZpravy.ohlaseni("nesmysl"))
    }

    func testJenDomaciSit() {
        for a in ["192.168.1.20", "10.0.0.5", "172.16.3.4", "172.31.0.1", "169.254.1.1", "127.0.0.1",
                  "::1", "fe80::1%en0", "fd00::5", "::ffff:192.168.0.7"] {
            XCTAssertTrue(TvZpravy.jeDomaci(a), a)
        }
        for a in ["8.8.8.8", "172.32.0.1", "192.169.1.1", "2a00:1450::1", "300.1.1.1", "1.2.3", ""] {
            XCTAssertFalse(TvZpravy.jeDomaci(a), a)
        }
    }
}

final class JadroTests: XCTestCase {
    func testTextyZeSpolecneLogiky() {
        // text z core/I18n*.kt přes Jadro – stejný jako na Androidu
        let cs = Texty.jazyk
        defer { Texty.jazyk = cs }
        Texty.jazyk = "cs"
        XCTAssertEqual(Texty.t("m_home"), "Domů")
        XCTAssertEqual(Texty.t("test"), "Zkušební věta do TV")
        Texty.jazyk = "de"
        XCTAssertEqual(Texty.t("m_home"), "Start")
        XCTAssertEqual(Texty.t("test"), "Testsatz an TV")   // od 26. 11. 2026 má iPhone texty i v němčině
        Texty.jazyk = "ja"
        XCTAssertEqual(Texty.t("test"), "Test sentence to TV")   // jazyk, který aplikace nemá → angličtina
    }
}

/// Vlastní spojení s PS5 (bez chiaki-ng): Kotlin v Jadru (RpRelaceIos) + síť ve Swiftu (RpSit). Na adrese bez PS5
/// (127.0.0.1, port 9295 zavřený) musí relace skončit sama – odmítnutím spojení, nejpozději po 5 s.
final class RpSpojeniTests: XCTestCase {
    private final class Vysledek: @unchecked Sendable { var odmitnuti = "?"; var duvod = "" }

    func testRelaceBezKonzoleSkonciOdmitnutim() {
        let konec = expectation(description: "konec relace")
        let v = Vysledek()
        let host = Ps5Host(ip: "127.0.0.1", nazev: "zkouška", registKey: Data(count: 16), morning: Data(count: 16))
        let soubor = FileManager.default.temporaryDirectory.appendingPathComponent("rp-zkouska.txt")
        let s = RpSpojeniPs5(host: host, rozliseni: 3, fps: 30, souborZaznamu: soubor,
                             onPripojeno: {}, onKod: { _ in }, onSnimek: { _ in true },
                             onKonec: { duvod, odmitnuti, _ in v.duvod = duvod; v.odmitnuti = odmitnuti; konec.fulfill() })
        s.start()
        wait(for: [konec], timeout: 15)
        XCTAssertEqual(v.odmitnuti, "UNREACHABLE", v.duvod)
        // záznam spojení se zapsal a nejsou v něm klíče
        let zaznam = (try? String(contentsOf: soubor, encoding: .utf8)) ?? ""
        XCTAssertTrue(zaznam.contains("žádost o relaci"), zaznam)
        XCTAssertFalse(zaznam.contains("127.0.0.1"), zaznam)
    }
}
