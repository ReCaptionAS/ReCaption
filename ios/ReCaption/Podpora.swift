// Podpořit ReCaption ☕ (jako Android od 1.00): dobrovolný příspěvek převodem, nic se jím neodemyká. Na Domů šedý řádek
// (otevře stránku v Safari) a v TV čtvereček vpravo dole na úvodní obrazovce – zpráva podpora s PNG čtverečku QR platby
// (aplikace v TV ho bez spojení s telefonem nemá, takže ho testeři obchodu LG neuvidí).

import Foundation
import CoreImage
import UIKit
import Jadro

enum Podpora {
    static var adresa: URL? { URL(string: ReCaptionJadro.shared.podporaAdresa()) }

    /// Zpráva pro TV: čtvereček je rovnou QR platba (skenuje se v aplikaci banky) podle jazyka aplikace;
    /// spočítá se znovu jen po změně jazyka.
    private static var posledni: (jazyk: String, zprava: String?)?
    static var zprava: String? {
        let jazyk = Texty.jazyk
        if let p = posledni, p.jazyk == jazyk { return p.zprava }
        let z = vyrob(ReCaptionJadro.shared.podporaPlatba(lang: jazyk))
        posledni = (jazyk, z)
        return z
    }

    private static func vyrob(_ text: String) -> String? {
        guard let filtr = CIFilter(name: "CIQRCodeGenerator") else { return nil }
        filtr.setValue(Data(text.utf8), forKey: "inputMessage")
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
    }
}
