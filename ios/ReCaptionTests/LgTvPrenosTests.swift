import XCTest
@testable import ReCaption

/// Čtení balíčku pro TV LG (LgTvPrenos.swift): archiv ar, gzip a tar jako u ReCaption-LG.ipk. Zkušební balíček
/// (verze 1.6.9, jména se „./“ jako z nástrojů LG) je vyrobený mimo aplikaci standardním tar/gzip.
final class LgTvPrenosTests: XCTestCase {
    private let ipk = Data(base64Encoded:
        "ITxhcmNoPgpkZWJpYW4tYmluYXJ5ICAgOTQ2Njg0ODAwICAgMCAgICAgMCAgICAgMTAwNjQ0ICA0ICAgICAgICAgYAoyLjAKY29u" +
        "dHJvbC50YXIuZ3ogIDk0NjY4NDgwMCAgIDAgICAgIDAgICAgIDEwMDY0NCAgMTU4ICAgICAgIGAKH4sIAIJyCWsC/+3NsQ6CMBSF" +
        "4TvzFDxBLbSWyOYbOLk3TaNEAqYUB5/ehtFdHfy/5dycnOSqXZinnOZRPkcXztoti/fUumtFd9qY1jZu67u9cVJr+YJ1yT6Vl/Kf" +
        "Tj7c/CX2dXiqFIO/52GeVH5U55iWcvZ1o5w6VMcUrkOOIa+pjP04VgIAAAAAAAAAAAAAAAAA+KEXDB+jWAAoAABkYXRhLnRhci5n" +
        "eiAgICAgOTQ2Njg0ODAwICAgMCAgICAgMCAgICAgMTAwNjQ0ICAxNjcgICAgICAgYAofiwgAgnIJawL/7dHLCsIwEIXhPIpkLUl6" +
        "sUHfJtQKkdqGpO1C8d1NXXbnRgT/b3OYOZuBUXpOUQfX37QLofetm/w4JN3eVexaF9ZJTcta+uEyqmsaB/EhkzV1/c5sm8YcSmGs" +
        "qaqyLpp1X1hbWbEz4gvmNLmYTxH/6SH9WZ7k5t1yL5cupjzkrlCNOsqnAAAAAAAAAAAAAAAAAAD8kBdPQMNbACgAAAo=")!

    func testControlAAppinfo() {
        let control = LgIpkCteni.soubor(ipk, clen: "control.tar.gz", cesta: "control")
        XCTAssertNotNil(control)
        XCTAssertTrue(String(decoding: control ?? Data(), as: UTF8.self).contains("Version: 1.6.9"))
        let appinfo = LgIpkCteni.soubor(ipk, clen: "data.tar.gz", cesta: "usr/palm/applications/cz.recaption.tv/appinfo.json")
        XCTAssertEqual(String(decoding: appinfo ?? Data(), as: UTF8.self), "{\"id\":\"cz.recaption.tv\",\"version\":\"1.6.9\"}")
    }

    func testChybejiciANesmysl() {
        XCTAssertNil(LgIpkCteni.soubor(ipk, clen: "data.tar.gz", cesta: "jiny.json"))
        XCTAssertNil(LgIpkCteni.soubor(ipk, clen: "jiny.tar.gz", cesta: "control"))
        XCTAssertNil(LgIpkCteni.soubor(Data("není balíček".utf8), clen: "control.tar.gz", cesta: "control"))
        XCTAssertNil(LgIpkCteni.soubor(ipk.prefix(200), clen: "data.tar.gz", cesta: "control"))
    }
}
