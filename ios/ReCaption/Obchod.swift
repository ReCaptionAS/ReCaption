// Sestavení pro TestFlight / App Store (codemagic.yaml, workflow iphone-testflight, a úloha testflight v ios.yml
// předají RECAPTION_OBCHOD=1 → Info.plist ReCaptionObchod). Běžné nepodepsané sestavení pro Sideloadly má „0“
// a chová se jako dosud.
//
// V sestavení z obchodu se neukazuje, co pravidla Applu nedovolují nebo co tam nedává smysl:
//  - „Podpořit ReCaption“ (příspěvek převodem mimo nákupy Applu) – řádek na Domů i čtvereček posílaný do TV,
//  - „Nová verze“ s návodem na nové nahrání přes Sideloadly (aktualizuje TestFlight / App Store),
//  - „Aplikace poběží do …“ (7 dní platí jen pro nahrání zdarma),
//  - odkaz na návod k nahrání přes Sideloadly v Nápovědě.
// Rozbor pravidel: ReCaption-data/navrhy/iphone-appstore.md.

import Foundation

enum Obchod {
    static let zObchodu: Bool = (Bundle.main.object(forInfoDictionaryKey: "ReCaptionObchod") as? String) == "1"
}
