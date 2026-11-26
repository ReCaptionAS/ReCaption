// Uložit snímky do telefonu (jako SnapSaver na Androidu, ⚙ → Ladění a hlášení): seznam hotových dávek; u každé Sdílet jako
// ZIP (systémové sdílení – Uložit do Souborů, AirDrop, zpráva…) nebo Uložit do Fotek (jen přidání, iOS se jednou zeptá).
// ZIP se skládá mimo hlavní vlákno do dočasné složky (jediný soubor ReCaption-snimky.zip, starý se přepíše).

import SwiftUI
import Photos
import UIKit
import Jadro

struct UlozitSnimkyScreen: View {
    @ObservedObject private var snimky = ZaznamSnimku.shared
    @State private var pracuje = false
    @State private var vysledek: String?
    @State private var chyba = false
    @State private var sdilet: URL?

    private func t(_ k: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: k) }

    var body: some View {
        Form {
            if let v = vysledek {
                Section { Text(v).foregroundColor(chyba ? .red : .green) }
            }
            if snimky.davky.isEmpty {
                Section { Text(t("snap_none")).foregroundColor(.secondary) }
            }
            ForEach(snimky.davky, id: \.self) { d in
                Section(Self.popis(d)) {
                    Button(t("snap_share_zip")) { zip(d) }
                    Button(Texty.t("sn_fotky")) { doFotek(d) }
                }
                .disabled(pracuje)
            }
            if pracuje {
                Section { HStack { ProgressView(); Text(t("snap_working")) } }
            }
        }
        .navigationTitle(t("snap_row"))
        .sheet(item: Binding(get: { sdilet.map { SdilenySoubor(url: $0) } }, set: { sdilet = $0?.url })) { s in
            SdileniView(polozky: [s.url])
        }
    }

    /// „Dávka 3 · 14:05:12 · 42 ks“ (snap_batch) – číslo a čas ze jména složky davka-<n>-<HHmmss>.
    static func popis(_ d: URL) -> String {
        let c = d.lastPathComponent.split(separator: "-").map(String.init)
        let n = c.count > 1 ? c[1] : "?"
        var cas = c.count > 2 ? c[2] : ""
        if cas.count == 6 {
            let z = Array(cas)
            cas = String(z[0...1]) + ":" + String(z[2...3]) + ":" + String(z[4...5])
        }
        let pocet = jpegy(d).count
        return ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "snap_batch")
            .replacingOccurrences(of: "%n", with: n).replacingOccurrences(of: "%t", with: cas)
            .replacingOccurrences(of: "%c", with: "\(pocet)")
    }

    static func jpegy(_ d: URL) -> [URL] {
        ((try? FileManager.default.contentsOfDirectory(at: d, includingPropertiesForKeys: nil)) ?? [])
            .filter { $0.pathExtension.lowercased() == "jpg" }
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
    }

    private func zip(_ d: URL) {
        pracuje = true; vysledek = nil
        Task {
            let url: URL? = await Task.detached(priority: .userInitiated) {
                let soubory = ((try? FileManager.default.contentsOfDirectory(at: d, includingPropertiesForKeys: nil)) ?? [])
                    .sorted { $0.lastPathComponent < $1.lastPathComponent }
                    .compactMap { u -> (String, Data)? in
                        guard let data = try? Data(contentsOf: u) else { return nil }
                        return (d.lastPathComponent + "/" + u.lastPathComponent, data)
                    }
                let cil = FileManager.default.temporaryDirectory.appendingPathComponent("ReCaption-snimky.zip")
                try? FileManager.default.removeItem(at: cil)
                do { try ZipBezKomprese.zip(soubory).write(to: cil); return cil } catch { return nil }
            }.value
            pracuje = false
            if let url { sdilet = url } else { chyba = true; vysledek = t("snap_fail") }
            Zaznam.pis("SNAPSAVE|zip " + (url == nil ? "chyba" : "ok"))
        }
    }

    private func doFotek(_ d: URL) {
        pracuje = true; vysledek = nil
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { stav in
            guard stav == .authorized || stav == .limited else {
                DispatchQueue.main.async { pracuje = false; chyba = true; vysledek = t("snap_fail") }
                return
            }
            let soubory = Self.jpegy(d)
            PHPhotoLibrary.shared().performChanges({
                for u in soubory { PHAssetCreationRequest.forAsset().addResource(with: .photo, fileURL: u, options: nil) }
            }) { ok, _ in
                DispatchQueue.main.async {
                    pracuje = false
                    chyba = !ok
                    vysledek = ok ? Texty.t("sn_fotky_ok") : t("snap_fail")
                    Zaznam.pis("SNAPSAVE|fotky \(soubory.count) " + (ok ? "ok" : "chyba"))
                }
            }
        }
    }
}

private struct SdilenySoubor: Identifiable {
    let url: URL
    var id: String { url.path }
}

/// Systémové sdílení (UIActivityViewController) – i pro Záznam v síti a další soubory.
struct SdileniView: UIViewControllerRepresentable {
    let polozky: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: polozky, applicationActivities: nil)
    }
    func updateUIViewController(_ c: UIActivityViewController, context: Context) {}
}
