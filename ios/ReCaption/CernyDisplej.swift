// Černý displej (jako BlackScreenActivity na Androidu, tlačítko ☾ na Domů): iPhone u TV celou hru svítí – tady je černá přes
// celou obrazovku a jas skoro na nule, displej ale nezhasne (iOS by aplikaci zastavil a čtení by stálo). Zpět jedním klepnutím;
// „Klepnutím zpět“ (bs_hint) 3 s po otevření. Po konci spojení s PS5 se zavře samo (Domu).

import SwiftUI
import UIKit

struct CernyDisplej: View {
    let zavrit: () -> Void
    @State private var napoveda = true
    @State private var puvodniJas: CGFloat = 0.5

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if napoveda {
                Text(Texty.t("bs_hint")).foregroundColor(Color(white: 0.35)).font(.footnote)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture { zavrit() }
        .statusBarHidden(true)
        .persistentSystemOverlays(.hidden)
        .onAppear {
            puvodniJas = UIScreen.main.brightness
            UIScreen.main.brightness = 0.01
            DispatchQueue.main.asyncAfter(deadline: .now() + 3) { napoveda = false }
        }
        .onDisappear { UIScreen.main.brightness = puvodniJas }
    }
}
