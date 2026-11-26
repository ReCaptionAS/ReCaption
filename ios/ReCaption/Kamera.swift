// Načtení kamerou (jako LgScanActivity na Androidu): osmimístný kód a adresa z obrazovky PS5, adresa a Passphrase
// z obrazovky Developer Mode v TV LG. Text čte VisionKit (DataScannerViewController, iOS 16+, iPhone XS a novější –
// jinde se tlačítko neukáže), co z něj platí, rozhoduje sdílené jádro (core/LgScan, core/Ps5CodeScan, údaj platí po
// dvou stejných čteních). Povolení kamery se žádá až po stisku tlačítka; nic se nefotí, neukládá ani neposílá.

import SwiftUI
import AVFoundation
import VisionKit
import Jadro

enum KameraRezim {
    case ps5Kod, ps5Ip, lg
}

/// Výsledek čtení: u PS5 jen [hodnota], u TV LG adresa a Passphrase (kterékoli může chybět).
struct KameraVysledek {
    var hodnota = ""
    var ip = ""
    var passphrase = ""
}

private func tj(_ klic: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: klic) }

/// Malé tlačítko „📷 Načíst kamerou“ pod políčkem. Bez podpory VisionKit (starší iPhone, simulátor) se neukáže.
struct KameraTlacitko: View {
    let rezim: KameraRezim
    let hotovo: (KameraVysledek) -> Void

    @State private var otevreno = false
    @State private var vysvetlit = false
    @State private var zakazano = false

    static var dostupna: Bool {
        if #available(iOS 16.0, *) { return DataScannerViewController.isSupported }
        return false
    }

    var body: some View {
        if Self.dostupna {
            VStack(alignment: .leading, spacing: 6) {
                Button("📷 " + tj(nazev)) { stisk() }
                    .accessibilityIdentifier("kamera")
                if zakazano {
                    Text(tj("km_denied")).font(.footnote).foregroundColor(.orange)
                }
            }
            .alert(tj("km_scan"), isPresented: $vysvetlit) {
                Button(tj("km_use")) { pozadat() }
                Button(Texty.t("ps5_zrusit"), role: .cancel) {}
            } message: {
                Text(tj("km_why"))
            }
            .fullScreenCover(isPresented: $otevreno) {
                if #available(iOS 16.0, *) {
                    KameraObrazovka(rezim: rezim) { v in
                        otevreno = false
                        if let v { hotovo(v) }
                    }
                }
            }
        }
    }

    private var nazev: String {
        switch rezim {
        case .ps5Kod: return "km_scan_ps5"
        case .ps5Ip: return "km_scan_ps5ip"
        case .lg: return "km_scan"
        }
    }

    private func stisk() {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: zakazano = false; otevreno = true
        case .notDetermined: vysvetlit = true   // k čemu kamera je, řekne okno před dotazem systému (km_why jako na Androidu)
        default: zakazano = true
        }
    }

    private func pozadat() {
        AVCaptureDevice.requestAccess(for: .video) { ano in
            DispatchQueue.main.async {
                zakazano = !ano
                if ano { otevreno = true }
            }
        }
    }
}

/// Kamera přes celou obrazovku: náhled, pokyn kam mířit, co je zatím přečtené a Použít / Zrušit.
@available(iOS 16.0, *)
private struct KameraObrazovka: View {
    let rezim: KameraRezim
    let konec: (KameraVysledek?) -> Void

    @State private var vysledek = KameraVysledek()
    @State private var nejiste = false
    @State private var chyba = false
    @State private var hlasovani = KameraHlasovani()
    /// Po prvním jistém čtení u PS5 už nic dalšího (časovač mezitím může poslat další snímek).
    @State private var skonceno = false

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.black.ignoresSafeArea()
            if !chyba {
                CteniTextu(radky: zpracuj, selhalo: { chyba = true })
                    .ignoresSafeArea()
            }
            VStack(alignment: .leading, spacing: 10) {
                if chyba {
                    Text(tj("km_cam_fail")).foregroundColor(.red)
                } else {
                    Text(tj(pokyn)).foregroundColor(.white)
                }
                if rezim == .lg {
                    Text(tj("km_found_ip").replacingOccurrences(of: "%s", with: vysledek.ip.isEmpty ? tj("km_none") : vysledek.ip))
                        .foregroundColor(vysledek.ip.isEmpty ? .gray : .green)
                    Text(tj("km_found_pass").replacingOccurrences(of: "%s", with: vysledek.passphrase.isEmpty ? tj("km_none") : vysledek.passphrase))
                        .foregroundColor(vysledek.passphrase.isEmpty ? .gray : .green)
                    if nejiste { Text(tj("km_unsure")).font(.footnote).foregroundColor(.orange) }
                }
                HStack(spacing: 10) {
                    if rezim == .lg {
                        Button(tj("km_use")) { konec(vysledek) }
                            .disabled(vysledek.ip.isEmpty && vysledek.passphrase.isEmpty)
                            .padding(.horizontal, 16).padding(.vertical, 10)
                            .background(Color.yellow).foregroundColor(.black).cornerRadius(10)
                        Button(tj("km_again")) { hlasovani.vymazat(); vysledek = KameraVysledek(); nejiste = false }
                            .padding(.horizontal, 16).padding(.vertical, 10)
                            .background(Color(white: 0.25)).foregroundColor(.white).cornerRadius(10)
                    }
                    Spacer()
                    Button(Texty.t("ps5_zrusit")) { konec(nil) }
                        .padding(.horizontal, 16).padding(.vertical, 10)
                        .background(Color(white: 0.25)).foregroundColor(.white).cornerRadius(10)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.black.opacity(0.75))
        }
    }

    private var pokyn: String {
        switch rezim {
        case .ps5Kod: return "km_aim_ps5"
        case .ps5Ip: return "km_aim_ps5ip"
        case .lg: return "km_aim"
        }
    }

    /// Řádky textu jednoho čtení → hlasování v jádru. U PS5 se po jistém čtení rovnou zavře (kód se pak hned spáruje).
    private func zpracuj(_ radky: [String]) {
        guard !skonceno else { return }
        switch rezim {
        case .ps5Kod:
            let k = hlasovani.kodPs5(radky: radky)
            if !k.isEmpty { skonceno = true; konec(KameraVysledek(hodnota: k)) }
        case .ps5Ip:
            let ip = hlasovani.ipPs5(radky: radky)
            if !ip.isEmpty { skonceno = true; konec(KameraVysledek(hodnota: ip)) }
        case .lg:
            let r = hlasovani.lg(radky: radky)
            if !r.ip.isEmpty { vysledek.ip = r.ip }
            if !r.passphrase.isEmpty { vysledek.passphrase = r.passphrase; nejiste = r.nejiste }
        }
    }
}

/// VisionKit: živé čtení textu. Každé ~0,4 s pošle všechny viditelné řádky shora dolů (jako jeden snímek ML Kitu na Androidu).
@available(iOS 16.0, *)
private struct CteniTextu: UIViewControllerRepresentable {
    let radky: ([String]) -> Void
    let selhalo: () -> Void

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let v = DataScannerViewController(recognizedDataTypes: [.text()], qualityLevel: .accurate,
                                          recognizesMultipleItems: true, isHighFrameRateTrackingEnabled: false,
                                          isHighlightingEnabled: true)
        v.delegate = context.coordinator
        context.coordinator.spustit(v)
        return v
    }

    func updateUIViewController(_ v: DataScannerViewController, context: Context) {}

    static func dismantleUIViewController(_ v: DataScannerViewController, coordinator: Koordinator) {
        coordinator.zastavit()
        v.stopScanning()
    }

    func makeCoordinator() -> Koordinator { Koordinator(radky: radky, selhalo: selhalo) }

    @MainActor final class Koordinator: NSObject, DataScannerViewControllerDelegate {
        let radky: ([String]) -> Void
        let selhalo: () -> Void
        private var casovac: Timer?
        /// Poslední viditelné položky (delegát je hlásí při každé změně), čte je časovač.
        private var polozky: [RecognizedItem] = []

        init(radky: @escaping ([String]) -> Void, selhalo: @escaping () -> Void) {
            self.radky = radky
            self.selhalo = selhalo
        }

        func spustit(_ v: DataScannerViewController) {
            DispatchQueue.main.async { [weak self] in
                do { try v.startScanning() } catch { self?.selhalo() }
            }
            casovac = Timer.scheduledTimer(withTimeInterval: 0.4, repeats: true) { [weak self] _ in
                Task { @MainActor in self?.precti() }
            }
        }

        func zastavit() { casovac?.invalidate(); casovac = nil }

        private func precti() {
            var texty: [(CGFloat, CGFloat, String)] = []
            for p in polozky {
                if case .text(let t) = p {
                    let b = t.bounds
                    let y = min(b.topLeft.y, b.topRight.y)
                    let x = min(b.topLeft.x, b.bottomLeft.x)
                    for r in t.transcript.components(separatedBy: .newlines) where !r.isEmpty { texty.append((y, x, r)) }
                }
            }
            guard !texty.isEmpty else { return }
            radky(texty.sorted { abs($0.0 - $1.0) > 8 ? $0.0 < $1.0 : $0.1 < $1.1 }.map { $0.2 })
        }

        func dataScanner(_ dataScanner: DataScannerViewController, didAdd addedItems: [RecognizedItem], allItems: [RecognizedItem]) {
            polozky = allItems
        }

        func dataScanner(_ dataScanner: DataScannerViewController, didUpdate updatedItems: [RecognizedItem], allItems: [RecognizedItem]) {
            polozky = allItems
        }

        func dataScanner(_ dataScanner: DataScannerViewController, didRemove removedItems: [RecognizedItem], allItems: [RecognizedItem]) {
            polozky = allItems
        }

        func dataScanner(_ dataScanner: DataScannerViewController, becameUnavailableWithError error: DataScannerViewController.ScanningUnavailable) {
            selhalo()
        }
    }
}
