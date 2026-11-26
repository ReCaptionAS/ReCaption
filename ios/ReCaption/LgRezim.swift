// Vývojářský režim TV LG z iPhonu (jako LgDevMode na Androidu): kolik dní zbývá (dotaz na službu LG s klíčem relace
// z TV, nejvýš jednou za hodinu) a prodloužení jednou denně – jen se zapnutou volbou „Prodlužovat vývojářský režim“
// (výchozí vypnuto, nabídne se jednou po prvním nahrání). Klíč relace se přečte z TV při nahrání a leží v Keychain;
// adresa s ním se nikam nezapisuje. Navíc řádek na Domů „ReCaption v TV LG X · nová Y – Aktualizovat v TV“.

import SwiftUI
import Citadel
import NIOCore
import Jadro

private func tj(_ klic: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: klic) }
/// Keychain: stejná služba jako klíč SSH v LgUlozeni, účet „relace_<adresa>“.
private let lgSluzba = "cz.recaption.lg"

@MainActor
final class LgRezim: ObservableObject {
    static let shared = LgRezim()

    /// Zbývající sekundy podle posledního čerstvého zjištění; -1 = nevíme.
    @Published private(set) var zbyva: Int64 = -1
    @Published private(set) var selhalo = false
    @Published private(set) var prodlouzeniSelhalo = false
    @Published private(set) var zjistuje = false

    private var prodluzuje = false
    private let d = UserDefaults.standard

    /// Volba „Prodlužovat vývojářský režim“ (lg_renew), výchozí vypnuto.
    static var prodluzovat: Bool {
        get { UserDefaults.standard.bool(forKey: "lg_prodluzovat") }
        set { UserDefaults.standard.set(newValue, forKey: "lg_prodluzovat") }
    }

    /// Nabídka prodlužování po prvním úspěšném nahrání – jen jednou.
    static var nabidnuto: Bool {
        get { UserDefaults.standard.bool(forKey: "lg_prodlouzeni_nabidnuto") }
        set { UserDefaults.standard.set(newValue, forKey: "lg_prodlouzeni_nabidnuto") }
    }

    private var ip: String { LgUlozeni.posledniIp }

    /// Má poslední TV uložený klíč relace (jinak se nic zjistit nedá)?
    var maRelaci: Bool { !ip.isEmpty && Self.relace(ip) != nil }

    func nacti() {
        let ted = Self.ms()
        zbyva = LgPomoc.shared.zbyvaTed(sekund: Int64(d.object(forKey: "lg_rezim_sek_" + ip) as? Int ?? -1),
                                        zjisteno: Int64(d.object(forKey: "lg_rezim_kdy_" + ip) as? Int ?? 0), ted: ted)
    }

    /// Zjistit zbývající dobu (ručně kdykoli, jinak nejvýš jednou za hodinu).
    func zjistit(rucne: Bool = false) {
        nacti()
        let ip = self.ip
        guard !ip.isEmpty, !zjistuje, let token = Self.relace(ip) else { return }
        let ted = Self.ms()
        guard LgPomoc.shared.zjistit(posledniPokus: Int64(d.integer(forKey: "lg_rezim_pokus_" + ip)), ted: ted, rucne: rucne) else { return }
        d.set(Int(ted), forKey: "lg_rezim_pokus_" + ip)
        zjistuje = true
        Task {
            let odpoved = await Self.zeptat(LgPomoc.shared.adresaKontroly, token)
            let sek = odpoved.map { LgPomoc.shared.zbyva(odpoved: $0, ted: Self.ms()) } ?? -1
            if sek >= 0 {
                d.set(Int(sek), forKey: "lg_rezim_sek_" + ip)
                d.set(Int(Self.ms()), forKey: "lg_rezim_kdy_" + ip)
            }
            selhalo = sek < 0
            zjistuje = false
            nacti()
        }
    }

    /// Prodloužit (jen se zapnutou volbou, nejvýš jednou denně, po neúspěchu za 3 h).
    func prodlouzitKdyzTreba() {
        let ip = self.ip
        guard Self.prodluzovat, !ip.isEmpty, !prodluzuje else { return }
        let ted = Self.ms()
        let sek = Int64(d.object(forKey: "lg_rezim_sek_" + ip) as? Int ?? -1)
        let kdy = Int64(d.object(forKey: "lg_rezim_kdy_" + ip) as? Int ?? 0)
        guard LgPomoc.shared.prodlouzit(posledniPokus: Int64(d.integer(forKey: "lg_prodl_pokus_" + ip)), ted: ted, sekund: sek, zjisteno: kdy) else { return }
        guard let token = Self.relace(ip) else {
            d.set(Int(LgPomoc.shared.neuspesnyPokus(ted: ted)), forKey: "lg_prodl_pokus_" + ip)
            return
        }
        d.set(Int(ted), forKey: "lg_prodl_pokus_" + ip)
        prodluzuje = true
        Task {
            let odpoved = await Self.zeptat(LgPomoc.shared.adresaProdlouzeni, token)
            let ok = odpoved.map { LgPomoc.shared.prodlouzeno(odpoved: $0) } ?? false
            prodlouzeniSelhalo = !ok
            Zaznam.pis("LGDEV|renew|" + (ok ? "ok" : "chyba"))
            if !ok { d.set(Int(LgPomoc.shared.neuspesnyPokus(ted: ted)), forKey: "lg_prodl_pokus_" + ip) }
            prodluzuje = false
            if ok { zjistit(rucne: true) }
        }
    }

    /// Text řádku: „Zbývá dní: N“ / „méně než den (N h)“ / „zatím neznámé“.
    var text: String {
        if zbyva < 0 { return tj(selhalo ? "lg_dev_fail" : "lg_dev_unknown") }
        let dni = zbyva / 86_400
        if dni >= 1 { return tj("lg_dev_days").replacingOccurrences(of: "%d", with: "\(dni)") }
        return tj("lg_dev_hours").replacingOccurrences(of: "%d", with: "\(zbyva / 3600)")
    }

    var brzy: Bool { LgPomoc.shared.brzyVyprsi(zbyva: zbyva) }

    // MARK: klíč relace (Keychain) a dotaz na službu LG

    private static func ms() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    nonisolated static func relace(_ ip: String) -> String? {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: lgSluzba, kSecAttrAccount as String: "relace_" + ip,
                                     kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var vysledek: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess, let d = vysledek as? Data else { return nil }
        return String(data: d, encoding: .utf8)
    }

    nonisolated static func ulozRelaci(_ ip: String, _ token: String) {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: lgSluzba, kSecAttrAccount as String: "relace_" + ip]
        SecItemDelete(dotaz as CFDictionary)
        var pridat = dotaz
        pridat[kSecValueData as String] = Data(token.utf8)
        pridat[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(pridat as CFDictionary, nil)
    }

    /// Přečte klíč relace z TV po spojení (jako LgInstaller na Androidu); nepovede se = nevadí, jen se dny neukážou.
    nonisolated static func prectiRelaci(_ ssh: SSHClient, ip: String) async {
        do {
            let sftp = try await ssh.openSFTP()
            defer { Task { try? await sftp.close() } }
            let obsah = try await sftp.withFile(filePath: LgPomoc.shared.cestaRelace, flags: .read) { try await $0.readAll() }
            guard obsah.readableBytes <= 4096 else { return }
            let text = String(decoding: obsah.getBytes(at: obsah.readerIndex, length: obsah.readableBytes) ?? [], as: UTF8.self)
            let token = LgPomoc.shared.klicRelace(text: text)
            if !token.isEmpty { ulozRelaci(ip, token) }
        } catch {
            Zaznam.pis("LGDEV|klíč relace nejde přečíst")
        }
    }

    /// GET na službu LG; tělo odpovědi (nejvýš 16 kB), jinak nil. Bez přesměrování, adresa se nezapisuje.
    private static func zeptat(_ zaklad: String, _ token: String) async -> String? {
        guard let url = URL(string: zaklad + token) else { return nil }
        var poz = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8)
        poz.httpMethod = "GET"
        guard let r = try? await URLSession.shared.data(for: poz, delegate: LgBezPresmerovani()),
              (r.1 as? HTTPURLResponse)?.statusCode == 200, r.0.count <= 16_384 else { return nil }
        return String(decoding: r.0, as: UTF8.self)
    }
}

private final class LgBezPresmerovani: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest) async -> URLRequest? { nil }
}

/// Nejnovější verze aplikace pro TV LG (tv-verze.txt z vydání latest), nejvýš jednou za 6 h (jako TvPackages na Androidu).
@MainActor
final class LgVerzeTv: ObservableObject {
    static let shared = LgVerzeTv()
    @Published private(set) var nova: String = UserDefaults.standard.string(forKey: "lg_tv_verze") ?? ""

    func zkontrolovat() {
        let d = UserDefaults.standard
        let ted = Date().timeIntervalSince1970
        guard ted - d.double(forKey: "lg_tv_verze_kdy") >= 6 * 3600 else { return }
        d.set(ted, forKey: "lg_tv_verze_kdy")
        Task {
            guard let url = URL(string: LgTv.shared.verzeAdresa),
                  let r = try? await URLSession.shared.data(from: url),
                  (r.1 as? HTTPURLResponse)?.statusCode == 200, r.0.count < 64 else { return }
            let v = LgTv.shared.verzeBalicku(text: String(decoding: r.0, as: UTF8.self))
            guard v.ok else { return }
            d.set(v.hodnota, forKey: "lg_tv_verze")
            nova = v.hodnota
        }
    }
}

/// Řádky na Domů pod TV: „ReCaption v TV LG 1.5.44 · nová 1.5.45“ s tlačítkem Aktualizovat v TV (jen připojená TV LG
/// se starší verzí) a varování, že vývojářský režim brzy vyprší. Při zobrazení se jednou zkontroluje verze a případně prodlouží režim.
struct LgDomuRadky: View {
    let televize: [TvZpravy.Ohlaseni]
    @ObservedObject private var verze = LgVerzeTv.shared
    @ObservedObject private var rezim = LgRezim.shared

    var body: some View {
        let stara = televize.first { $0.platforma == "webos" && starsi($0.verze) }
        let lg = televize.contains { $0.platforma == "webos" }
        VStack(alignment: .leading, spacing: 8) {
            if let tv = stara {
                HStack(spacing: 12) {
                    Circle().fill(Color(red: 0.98, green: 0.62, blue: 0.25)).frame(width: 10, height: 10)
                    Text("ReCaption " + tj("h_ver_tv").replacingOccurrences(of: "%s", with: "LG " + (tv.verze ?? "")) +
                         " · " + tj("h_ver_new").replacingOccurrences(of: "%s", with: verze.nova))
                        .foregroundColor(.white)
                }
                NavigationLink(destination: LgNahraniScreen()) {
                    Text(tj("lg_update"))
                        .padding(.horizontal, 14).padding(.vertical, 8)
                        .background(Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)).foregroundColor(.black).cornerRadius(10)
                }
                .padding(.leading, 22)
                .accessibilityIdentifier("lg_aktualizovat")
            }
            if lg, rezim.brzy {
                Text(tj("lg_dev_warn")).font(.footnote).foregroundColor(.orange).padding(.leading, 22)
            }
        }
        .onAppear {
            verze.zkontrolovat()
            rezim.zjistit()
            rezim.prodlouzitKdyzTreba()
        }
    }

    private func starsi(_ v: String?) -> Bool {
        guard let v, !v.isEmpty, !verze.nova.isEmpty else { return false }
        return LgPomoc.shared.porovnat(a: v, b: verze.nova) < 0
    }
}
