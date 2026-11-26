import XCTest
@testable import ReCaption

/// Odemčení klíče z Key Serveru TV LG (LgNahrani.swift): EVP_BytesToKey + AES-128-CBC (CommonCrypto), převod v Jadru
/// (LgTv.openssh) a načtení knihovnou Citadel. Zkušební klíč 512 bitů z openssl, heslo A1B2C3 (jako Passphrase z TV).
final class LgNahraniTests: XCTestCase {
    private let pem = "-----BEGIN RSA PRIVATE KEY-----\r\nProc-Type: 4,ENCRYPTED\r\nDEK-Info: AES-128-CBC,58A7E79749348E4DAAADA7BC8D2BE15B\r\n\r\n" +
        "V0bBRbU6grls6AIeiY3pfidg3W4izv7s2R6gVO1g1QdxXeunuJfmqnbW0w0Z5ON1\nBELdIVISz4yS3eZkYk+SC6fBfITgQE6iK0+7TeAVo2V077hasPJK8Yd/A+G32ik8\n" +
        "qC71M90vZHStkImgipLylZMMyhTFj7uIEhp5j9DJfE4S727cAnNXnaelStadBaVb\npaUEe1E7jWMqjRY4qpbuGwnlQjjCF1mV5xeTvmcVyuAm5XEoFfpSICVFby6cFQT5\n" +
        "UMnJBwU8v/poJxJIoEwTbGQCqY8RWXIVQ0zkwzv+NXBzFk4v6wvQg8pCWV+3L5V7\nx7FlSp+rnFDCPwwSltqDVDybt+Ae3aR1X3kVpqU1+WToifwaRf8YQD0XUq+lwkxB\n" +
        "ocBA321uGE2eI30E5kKVh0fdKfilh4Rwt3q06bTABQw=\n-----END RSA PRIVATE KEY-----\n"

    func testSpravnaPassphrase() {
        XCTAssertTrue(LgInstalator.zkusOdemknout(pemText: pem, heslo: "A1B2C3"))
    }

    func testSpatnaPassphrase() {
        XCTAssertFalse(LgInstalator.zkusOdemknout(pemText: pem, heslo: "A1B2C4"))
        XCTAssertFalse(LgInstalator.zkusOdemknout(pemText: pem, heslo: "a1b2c3"))
    }
}
