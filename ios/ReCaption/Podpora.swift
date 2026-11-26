// Podpořit ReCaption ☕ (jako Android od 1.00): dobrovolný příspěvek převodem, nic se jím neodemyká. Na Domů šedý řádek
// (otevře stránku v Safari) a v TV čtvereček vpravo dole na úvodní obrazovce – zpráva podpora s PNG čtverečku
// (aplikace v TV ho bez spojení s telefonem nemá, takže ho testeři obchodu LG neuvidí).

import Foundation
import CoreImage
import UIKit
import Jadro

enum Podpora {
    static var adresa: URL? { URL(string: ReCaptionJadro.shared.podporaAdresa()) }

    /// Zpráva pro TV, spočítaná jednou (čtvereček se nemění).
    static let zprava: String? = {
        guard let filtr = CIFilter(name: "CIQRCodeGenerator") else { return nil }
        filtr.setValue(Data(ReCaptionJadro.shared.podporaAdresa().utf8), forKey: "inputMessage")
        filtr.setValue("M", forKey: "inputCorrectionLevel")
        guard let qr = filtr.outputImage else { return nil }
        // ostré body (bez rozmazání) zvětšené na ~480 px jako QrImage na Androidu
        let n = qr.extent.width
        let meritko = max(1, (480 / n).rounded(.down))
        let zvetseny = qr.samplingNearest().transformed(by: CGAffineTransform(scaleX: meritko, y: meritko))
        let ctx = CIContext()
        guard let cg = ctx.createCGImage(zvetseny, from: zvetseny.extent),
              let png = UIImage(cgImage: cg).pngData() else { return nil }
        return ReCaptionJadro.shared.podporaZprava(pngBase64: png.base64EncodedString())
    }()
}
