import XCTest
import Jadro
@testable import ReCaption

/// Typ TV a pomocník přihlášení pro Android TV (díly 4 a 7).
final class AndroidTvTests: XCTestCase {
    func testTextyVeVsechJazycichStejne() {
        let cs = Set(TextyAndroidTv.tabulky["cs"]!.keys)
        for kod in ["cs", "sk", "en", "pl", "de", "hu", "uk", "es", "fr", "it", "hi"] {
            XCTAssertEqual(Set(TextyAndroidTv.tabulky[kod].map { Array($0.keys) } ?? []), cs, kod)
            XCTAssertEqual(Set(TextyPrihlaseni.tabulky[kod].map { Array($0.keys) } ?? []),
                           Set(TextyPrihlaseni.tabulky["cs"]!.keys), kod)
        }
    }

    func testOdkazZTvJenDomaciSit() {
        let b = PrihlaseniBridge.shared
        XCTAssertEqual(b.odkaz(link: "recaption://login?h=192.168.1.20&p=8790&k=abcd2345&l=cs"), "192.168.1.20|8790|abcd2345|cs")
        XCTAssertNil(b.odkaz(link: "recaption://login?h=8.8.8.8&p=8790&k=abcd2345"))
        XCTAssertNil(b.odkaz(link: "recaption://kod?h=192.168.1.20&p=8790&k=abcd2345"))
        XCTAssertEqual(b.cesta(klic: "abcd2345"), "/p/abcd2345")
        XCTAssertTrue(b.telo(id: "AQIDBAUGBwg=", jmeno: "Zkouska").contains("app=1"))
    }
}
