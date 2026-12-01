// Spojení s aplikací ReCaption v TV LG / Samsung (stejné jako `TvSender` na Androidu).
// TV si iPhone najde sama: projde adresy domácí sítě na portu 8787 a připojí se WebSocketem.
// iPhone jen naslouchá, po připojení pošle `vitej` a pak hotové věty.
// Běží jen, když je aplikace otevřená (iOS na pozadí síť aplikaci zastaví).

import Foundation
import Network
import Jadro

final class TvServer {
    /// Stav pro obrazovku (volá se na hlavním vlákně).
    struct Stav: Equatable {
        var nasloucha = false
        var chyba: String?
        var televize: [TvZpravy.Ohlaseni] = []
        var pripojeno = 0
    }

    var onStav: ((Stav) -> Void)?
    /// Po ohlášení TV (pro zkoušku: rovnou poslat zkušební větu).
    var onOhlaseni: ((TvZpravy.Ohlaseni) -> Void)?

    private let fronta = DispatchQueue(label: "cz.recaption.tv")
    private var listener: NWListener?
    private var klienti: [ObjectIdentifier: NWConnection] = [:]
    private var ohlaseni: [ObjectIdentifier: TvZpravy.Ohlaseni] = [:]
    private var stav = Stav()
    private var aktualni: String?      // právě ukázaný titulek – dostane ho i TV, která se připojí později
    private var dalsiId = 1
    private var barvy: BarvyJmen?
    private var bezi = false
    private var pingy: DispatchSourceTimer?
    private static let maxKlientu = 4
    /// Ping všem připojeným jako `TvSender.PING_MS` na Androidu – ReCaption TV jako zobrazovač (`core/DisplayClient.kt`)
    /// podle něj pozná zmizelý iPhone (vybitý, mimo Wi‑Fi) a hledá znovu; TV LG / Samsung ho odbaví samy.
    private static let pingS = 15
    /// Zpráva „žiji“ jako `TvSender.ZIVY_MS` na Androidu – aplikace v TV (od 1.6.7) po 15 s bez zpráv schová titulek,
    /// takže po vypnutí iPhonu v TV nezůstane viset; starší aplikace v TV ji přeskočí.
    private static let zivyS = 5
    private var tik = 0

    func start() {
        fronta.async { self.otevri() }
    }

    func stop() {
        fronta.async {
            self.bezi = false
            self.pingy?.cancel()
            self.pingy = nil
            self.listener?.cancel()
            self.listener = nil
            self.klienti.values.forEach { $0.cancel() }
            self.klienti.removeAll()
            self.ohlaseni.removeAll()
            self.stav = Stav()
            self.oznam()
        }
    }

    /// Titulek do pruhu v TV; [original] = anglický text (do TV jen se zapnutým originálem).
    func ukaz(_ text: String, original: String? = nil) {
        fronta.async {
            // barvy jmen: jedna sada na hru (postava má celou dobu stejnou barvu), jiná hra = nová sada
            let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            if self.barvy?.hraId != hra { self.barvy = BarvyJmen(hraId: hra) }
            let casti = self.barvy?.casti(text: text, barevne: VzhledNastaveni.jmena)
            let zprava = TvZpravy.ukaz(id: self.dalsiId, text: text, casti: casti,
                                       vzhled: VzhledNastaveni.vzhled(original: original))
            self.dalsiId += 1
            self.aktualni = zprava
            self.rozesli(zprava)
        }
    }

    /// Hotová zpráva všem TV (úkol pod titulky).
    func posliZpravu(_ zprava: String) {
        fronta.async { self.rozesli(zprava) }
    }

    /// Nové volby vzhledu všem TV (po změně v Titulkách iPhonu).
    func posliNastaveni() {
        fronta.async { self.rozesli(VzhledNastaveni.zprava()) }
    }

    func skryj() {
        fronta.async {
            VzhledTv.shared.skryto(nyni: Int64(ProcessInfo.processInfo.systemUptime * 1000))
            self.aktualni = nil
            self.rozesli(TvZpravy.skryj(id: self.dalsiId))
            self.dalsiId += 1
        }
    }

    // MARK: - naslouchání

    private func otevri() {
        guard listener == nil else { return }
        bezi = true
        let ws = NWProtocolWebSocket.Options()
        ws.autoReplyPing = true
        ws.maximumMessageSize = 64 * 1024
        let parametry = NWParameters.tcp
        parametry.defaultProtocolStack.applicationProtocols.insert(ws, at: 0)
        parametry.allowLocalEndpointReuse = true
        guard let port = NWEndpoint.Port(rawValue: TvZpravy.port),
              let l = try? NWListener(using: parametry, on: port) else {
            stav.chyba = "port"
            oznam()
            znovuPozdeji()
            return
        }
        // ohlášení v síti (Bonjour) – zároveň vyvolá dotaz iOS na přístup k místní síti
        l.service = NWListener.Service(name: "ReCaption", type: "_recaption._tcp")
        l.newConnectionHandler = { [weak self] c in self?.prijmi(c) }
        l.stateUpdateHandler = { [weak self] s in
            guard let self else { return }
            switch s {
            case .ready:
                self.stav.nasloucha = true
                self.stav.chyba = nil
                self.oznam()
            case .failed(let e):
                self.stav.nasloucha = false
                self.stav.chyba = "\(e)"
                self.oznam()
                self.listener?.cancel()
                self.listener = nil
                self.znovuPozdeji()
            default:
                break
            }
        }
        listener = l
        l.start(queue: fronta)
        if pingy == nil {
            let t = DispatchSource.makeTimerSource(queue: fronta)
            t.schedule(deadline: .now() + .seconds(Self.zivyS), repeating: .seconds(Self.zivyS))
            t.setEventHandler { [weak self] in
                guard let self else { return }
                self.rozesli("{\"typ\":\"zivy\"}")
                self.tik += 1
                if self.tik % (Self.pingS / Self.zivyS) == 0 { self.pingVsem() }
            }
            t.resume()
            pingy = t
        }
    }

    private func pingVsem() {
        let meta = NWProtocolWebSocket.Metadata(opcode: .ping)
        let kontext = NWConnection.ContentContext(identifier: "ping", metadata: [meta])
        klienti.values.forEach { c in
            c.send(content: Data(), contentContext: kontext, isComplete: true,
                   completion: .contentProcessed { chyba in if chyba != nil { c.cancel() } })
        }
    }

    /// Port může chvíli držet předchozí běh – zkusit znovu za 2 s (jako `TvSender.start(retry = true)`).
    private func znovuPozdeji() {
        fronta.asyncAfter(deadline: .now() + 2) { [weak self] in
            guard let self, self.bezi else { return }
            self.otevri()
        }
    }

    private func prijmi(_ c: NWConnection) {
        guard bezi, klienti.count < Self.maxKlientu, Self.zDomaciSite(c.endpoint) else { c.cancel(); return }
        let id = ObjectIdentifier(c)
        c.stateUpdateHandler = { [weak self] s in
            guard let self else { return }
            switch s {
            case .ready:
                self.klienti[id] = c
                self.stav.pripojeno = self.klienti.count
                self.oznam()
                self.posli(TvZpravy.vitej, do: c)
                self.posli(VzhledNastaveni.zprava(), do: c)
                if !Obchod.zObchodu, let p = Podpora.zprava { self.posli(p, do: c) }   // ☕ čtvereček na úvodní obrazovce TV
                if let a = self.aktualni { self.posli(a, do: c) }
                self.cti(c)
            case .failed, .cancelled:
                self.odpoj(id)
            default:
                break
            }
        }
        c.start(queue: fronta)
    }

    private static func zDomaciSite(_ e: NWEndpoint) -> Bool {
        guard case let .hostPort(host, _) = e else { return false }
        switch host {
        case .ipv4(let a): return TvZpravy.jeDomaci("\(a)")
        case .ipv6(let a): return TvZpravy.jeDomaci("\(a)")
        case .name(let n, _): return TvZpravy.jeDomaci(n)
        @unknown default: return false
        }
    }

    private func cti(_ c: NWConnection) {
        c.receiveMessage { [weak self] data, kontext, _, chyba in
            guard let self else { return }
            if chyba != nil { c.cancel(); return }
            let meta = kontext?.protocolMetadata(definition: NWProtocolWebSocket.definition) as? NWProtocolWebSocket.Metadata
            if meta?.opcode == .close { c.cancel(); return }
            // změna vzhledu z nabídky OK v TV (jen povolené volby a hodnoty – VzhledTv.zmena) → uložit a poslat všem;
            // i nepřijatá žádost („podle hry“ iPhone neumí) dostane zpět platné volby, ať TV neukazuje, co neplatí
            if meta?.opcode == .text, let data, let text = String(data: data, encoding: .utf8),
               text.contains("\"zmen\"") {
                _ = VzhledNastaveni.zTv(text)
                self.rozesli(VzhledNastaveni.zprava())
            } else if meta?.opcode == .text, let data, let text = String(data: data, encoding: .utf8),
               let radek = TvZpravy.schopnosti(text) {
                // zkouška schopností TV (aplikace v TV 1.6.18) – jeden řádek do záznamu pro hlášení
                Zaznam.pis(radek)
            } else if meta?.opcode == .text, let data, let text = String(data: data, encoding: .utf8),
               let o = TvZpravy.ohlaseni(text) {
                self.ohlaseni[ObjectIdentifier(c)] = o
                Zaznam.pis("TV|ohlášení \(o.nazev) \(o.platforma ?? "") \(o.verze ?? "")")
                self.stav.televize = Array(self.ohlaseni.values)
                self.oznam()
                let hlaseni = self.onOhlaseni
                DispatchQueue.main.async { hlaseni?(o) }
            }
            self.cti(c)
        }
    }

    private func posli(_ text: String, do c: NWConnection) {
        let meta = NWProtocolWebSocket.Metadata(opcode: .text)
        let kontext = NWConnection.ContentContext(identifier: "zprava", metadata: [meta])
        c.send(content: Data(text.utf8), contentContext: kontext, isComplete: true,
               completion: .contentProcessed { chyba in if chyba != nil { c.cancel() } })
    }

    private func rozesli(_ text: String) {
        klienti.values.forEach { posli(text, do: $0) }
    }

    private func odpoj(_ id: ObjectIdentifier) {
        guard klienti.removeValue(forKey: id) != nil || ohlaseni[id] != nil else { return }
        Zaznam.pis("TV|odpojeno")
        ohlaseni.removeValue(forKey: id)
        stav.pripojeno = klienti.count
        stav.televize = Array(ohlaseni.values)
        oznam()
    }

    private func oznam() {
        let s = stav
        let f = onStav
        DispatchQueue.main.async { f?(s) }
    }
}
