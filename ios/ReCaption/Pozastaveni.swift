// ❚❚ Pozastavit (jako togglePause na Androidu): spojení s PS5 zůstane, ale nečte se obraz, nic se nepřekládá a pruh v TV
// je schovaný. ▶ pokračuje. Příznak čte dekódování snímků (Ps5Connection) z jiného vlákna, proto se zámkem.

import Foundation

enum Pozastaveni {
    private static let zamek = NSLock()
    private static var hodnota = false

    static var aktivni: Bool {
        get { zamek.lock(); defer { zamek.unlock() }; return hodnota }
        set { zamek.lock(); hodnota = newValue; zamek.unlock() }
    }

    /// Aplikace je na pozadí a spojení s PS5 se ještě drží (Ps5Model.doPozadi, nejvýš 25 s): snímky z PS5 se přijímají,
    /// ale nedekódují ani nečtou (iOS na pozadí dekodér nedá) – po návratu si dekodér vyžádá klíčový snímek.
    private static var pozadi = false
    static var naPozadi: Bool {
        get { zamek.lock(); defer { zamek.unlock() }; return pozadi }
        set { zamek.lock(); pozadi = newValue; zamek.unlock() }
    }
}
