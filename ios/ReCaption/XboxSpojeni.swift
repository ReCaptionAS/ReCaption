// Spojení s Xboxem (díl 8) – jen příjem obrazu, stejně jako XboxLink na Androidu: seznam konzolí (vypnutý Xbox se
// nebudí, jen se čeká), relace vzdáleného hraní xHome, WebRTC (knihovna stasel/WebRTC, BSD-3) jen s obrazem H.264,
// zpětná vazba o zobrazených snímcích každou sekundu (jinak Xbox po minutě spojení ukončí) a odpovědi na zprávy.
// Zvuk se nepřehrává ani nenahrává (RTCAudioSession ruční a vypnutá), ovladač se jen ohlásí a hned odhlásí.
// „Připojeno“ platí až s prvním snímkem. Snímky jdou do TitulkyCteni stejně jako z PS5.
// Na skutečném Xboxu neověřeno (ani na Androidu).

import Foundation
import CoreGraphics
import CoreVideo
import WebRTC
import Jadro

private func uptimeMs() -> Int64 { Int64(ProcessInfo.processInfo.systemUptime * 1000) }

@MainActor
final class XboxSpojeni: SpojeniKonzole {
    var onTitulek: ((String) -> Void)?
    var onUkol: ((String, SlozenyTitulek, UkolHry) -> Void)?
    var onTip: ((String, TipyHry) -> Void)? { didSet { titulky.onTip = onTip } }
    var onMenu: ((Int, MenuHry) -> Void)? { didSet { titulky.onMenu = onMenu } }
    var onTelefon: ((Int, TelefonHry) -> Void)? { didSet { titulky.onTelefon = onTelefon } }
    var onUpozorneni: ((Int, UpozorneniHry) -> Void)? { didSet { titulky.onUpozorneni = onUpozorneni } }
    var onRoh: ((Int, RohHry) -> Void)? { didSet { titulky.onRoh = onRoh } }

    var snimku: Int { pocty.prijato }
    var dekodovanychSnimku: Int { pocty.prijato }
    var poslednaVelikost: CGSize { pocty.velikost }

    let pocty = XboxPocty()
    private(set) lazy var titulky = TitulkyCteni(
        onZmena: { [weak self] text in Task { @MainActor in self?.onTitulek?(text) } },
        onUkol: { [weak self] text, slozeny, ukol in Task { @MainActor in self?.onUkol?(text, slozeny, ukol) } })

    private let konzoleId: String
    private let onZmena: (Ps5SpojeniStav) -> Void
    private var zastaveno = false
    private var relace: XboxRelace?
    private var dalsi: Task<Void, Never>?
    private let opakovani = XboxIos.Opakovani()
    private var bylVypnuty = false

    init(konzoleId: String, onZmena: @escaping (Ps5SpojeniStav) -> Void) {
        self.konzoleId = konzoleId
        self.onZmena = onZmena
    }

    private static func log(_ t: String) { XboxUcet.zaznam(t) }

    func pripojit() {
        zastaveno = false
        onZmena(.pripojovani)
        naplanovat(0)
    }

    func zadatKod(_ pin: String) {}

    func odpojit() {
        zastaveno = true
        dalsi?.cancel(); dalsi = nil
        relace?.zavrit()
        relace = nil
    }

    private func naplanovat(_ ms: Int64) {
        dalsi?.cancel()
        dalsi = Task { @MainActor [weak self] in
            if ms > 0 { try? await Task.sleep(nanoseconds: UInt64(ms) * 1_000_000) }
            guard let self, !Task.isCancelled else { return }
            await self.pokus()
        }
    }

    /// Jeden pokus o spojení (jako XboxLink.attempt).
    private func pokus() async {
        guard !zastaveno, relace == nil else { return }
        var zakladana: XboxRelace?
        do {
            let seznam = try await XboxUcet.shared.konzole()
            guard !zastaveno else { return }
            switch XboxIos.shared.pokus(seznam: seznam, id: konzoleId, bylVypnuty: bylVypnuty) {
            case 0:
                throw XboxChyba("NOT_FOUND", "konzole není na účtu")
            case 1, 2:
                if !bylVypnuty {
                    let stav = seznam.first { $0.id == konzoleId }?.stav ?? "?"
                    Self.log("Xbox \(stav) – čekám, až ho hráč zapne")
                    bylVypnuty = true
                }
                selhalo("OFFLINE")
            case 3:
                bylVypnuty = false
                onZmena(.pripojovani)
                naplanovat(XboxIos.shared.poZapnutiMs)
            default:
                let r = XboxRelace(konzoleId: konzoleId, vlastnik: self)
                relace = r
                zakladana = r
                try await r.otevrit()
            }
        } catch is XboxRelace.Zavreno {
            // relace se zavřela během zakládání (zastavení / konec odjinud) – nic dalšího
        } catch let e as XboxChyba {
            Self.log("chyba \(e.duvod): \(e.popis)")
            zalozeniSelhalo(e.duvod, zakladana)
        } catch {
            Self.log("chyba \(error)")
            zalozeniSelhalo("NETWORK", zakladana)
        }
    }

    /// Zakládání skončilo chybou; relaci, kterou mezitím ukončilo něco jiného (a už to nahlásilo), nehlásit znovu.
    private func zalozeniSelhalo(_ duvod: String, _ r: XboxRelace?) {
        guard !zastaveno else { return }
        if let r, relace !== r { return }
        relace?.zavrit(); relace = nil
        selhalo(duvod)
    }

    /// Neúspěch: rozhodnout o dalším pokusu (XboxRetry jako Android).
    private func selhalo(_ duvod: String) {
        guard !zastaveno else { return }
        let za = opakovani.selhalo(chyba: duvod, nyni: uptimeMs())
        let text = Texty.t(XboxIos.shared.textChyby(chyba: duvod))
        Self.log("stav \(duvod.lowercased())" + (za >= 0 ? ", znovu za \(za / 1000) s" : ", konec"))
        if za < 0 {
            onZmena(.konec(duvod: text))
            return
        }
        onZmena(duvod == "OFFLINE" ? .spi : .znovu(duvod: text))
        naplanovat(za)
    }

    /// Relace skončila (ICE, Xbox ji ukončil, bez obrazu) – platí jen pro aktuální relaci.
    func skoncila(_ r: XboxRelace, _ duvod: String) {
        guard relace === r else { return }
        relace?.zavrit(); relace = nil
        selhalo(duvod)
    }

    func prvniSnimek(_ r: XboxRelace) {
        guard relace === r, !zastaveno else { return }
        Self.log("spojeno (obraz chodí)")
        opakovani.spojeno(nyni: uptimeMs())
        onZmena(.pripojeno)
    }
}

/// Počty snímků (zapisuje vlákno WebRTC, čte hlavní vlákno).
final class XboxPocty {
    private let zamek = NSLock()
    private var _prijato = 0
    private var _posledni: Int64 = 0
    private var _velikost = CGSize.zero
    var prijato: Int { zamek.lock(); defer { zamek.unlock() }; return _prijato }
    var posledni: Int64 { zamek.lock(); defer { zamek.unlock() }; return _posledni }
    var velikost: CGSize { zamek.lock(); defer { zamek.unlock() }; return _velikost }
    /// Další snímek; vrací jeho pořadí (1 = první).
    func snimek(_ v: CGSize, _ cas: Int64) -> Int {
        zamek.lock(); defer { zamek.unlock() }
        _prijato += 1; _posledni = cas; _velikost = v
        return _prijato
    }
}

/// Jedna relace vzdáleného hraní: požadavky na xHome, WebRTC a datové kanály (jako XboxLink.Session).
@MainActor
final class XboxRelace: NSObject {
    struct Zavreno: Error {}

    private static let pripravaMs: Int64 = 90_000
    private static let vymenaMs: Int64 = 30_000

    private let konzoleId: String
    private weak var vlastnik: XboxSpojeni?
    private let pocty: XboxPocty
    private let titulky: TitulkyCteni
    private var zavreno = false
    private var proud: XboxIos.Proud?
    private var adresa: String?

    private var tovarna: RTCPeerConnectionFactory?
    private var pc: RTCPeerConnection?
    private var kanaly: [String: RTCDataChannel] = [:]
    private var nasi: [XboxIos.Kandidat] = []
    private var sbiraniHotovo = false
    private var iceSpojenoV: Int64 = 0
    private var zpetnaVazbaPoradi: Int64 = 0
    private var zpetnaVazbaOdeslano = 0
    private var klicovyV: Int64 = 0
    private var zalogovaneKanaly: Set<String> = []
    private var casovace: [Task<Void, Never>] = []
    /// Příjemce snímků musí žít s relací (stopa si ho drží jen slabě).
    private var prijemce: XboxSnimky?

    init(konzoleId: String, vlastnik: XboxSpojeni) {
        self.konzoleId = konzoleId
        self.vlastnik = vlastnik
        self.pocty = vlastnik.pocty
        self.titulky = vlastnik.titulky
    }

    private static func log(_ t: String) { XboxUcet.zaznam(t) }

    private func ziva() throws { if zavreno { throw Zavreno() } }

    private func pauza(_ ms: Int64) async throws {
        try? await Task.sleep(nanoseconds: UInt64(max(ms, 0)) * 1_000_000)
        try ziva()
    }

    private static func ok(_ st: Int) -> Bool { (200...299).contains(st) }

    /// Požadavek na `<adresa relace>/<co>`; při 401/403 jednou obnovit streamovací token a zopakovat.
    private func pozadavek(_ metoda: String, _ co: String, _ telo: String?) async throws -> (Int, String) {
        try ziva()
        guard let zaklad = adresa, let p = proud else { throw XboxChyba("NETWORK", "\(co) bez relace") }
        var r = await XboxUcet.http(metoda, zaklad + "/" + co, telo, hlavicky: XboxIos.shared.hlavickyRelace(gsToken: p.token))
        try ziva()
        if XboxIos.shared.vyprselToken(stav: Int32(r.0)) {
            Self.log("\(co) \(r.0) → obnovuji token")
            guard let novy = try? await XboxUcet.shared.obnovitProud() else { Self.log("obnova tokenu selhala"); return r }
            proud = novy
            r = await XboxUcet.http(metoda, zaklad + "/" + co, telo, hlavicky: XboxIos.shared.hlavickyRelace(gsToken: novy.token))
            Self.log("\(co) po obnově \(r.0)")
            try ziva()
        }
        return r
    }

    /// Založení a navázání relace.
    func otevrit() async throws {
        let s = try await XboxUcet.shared.proud()
        try ziva()
        proud = s
        let x = XboxIos.shared

        // 1. založení relace
        let (st, text) = await XboxUcet.http("POST", s.adresa + "/v5/sessions/home/play", x.teloHrani(konzoleId: konzoleId),
                                             hlavicky: x.hlavickyRelace(gsToken: s.token))
        try ziva()
        if x.vyprselToken(stav: Int32(st)) { throw XboxChyba("AUTH", "play \(st)") }
        guard Self.ok(st) else { throw XboxChyba(st == 0 ? "NETWORK" : "REFUSED", "play \(st)") }
        guard let cesta = x.cestaRelace(json: text) else { throw XboxChyba("REFUSED", "play bez relace") }
        adresa = x.adresaRelace(hostitel: s.adresa, cesta: cesta)
        Self.log("relace založena")

        // 2. čekání, až Xbox relaci připraví
        try await priprava(cesta)

        // 3. nastavení relace
        let (cs, ct) = try await pozadavek("GET", "configuration", nil)
        let keepAlive = Self.ok(cs) ? Int(x.keepAlive(json: ct)) : 20
        Self.log("keepalive \(keepAlive) s")

        // 4.–6. WebRTC, nabídka a kandidáti
        try postavit()
        try await nabidka()
        try await ice()

        // 7. udržování relace
        opakovane(prvni: Int64(keepAlive) * 1000, kazdych: Int64(keepAlive) * 1000) { [weak self] in
            guard let self else { return }
            if let r = try? await self.pozadavek("POST", "keepalive", XboxIos.shared.teloKeepAlive), !Self.ok(r.0) {
                Self.log("keepalive \(r.0)")
            }
            if self.zpetnaVazbaOdeslano > 0 { Self.log("zpětná vazba snímků: \(self.zpetnaVazbaOdeslano), snímků \(self.pocty.prijato)") }
        }
    }

    private func priprava(_ cesta: String) async throws {
        let konec = uptimeMs() + Self.pripravaMs
        var posledni: String?
        var connectOdeslan = false
        while uptimeMs() < konec {
            let (st, text) = try await pozadavek("GET", "state", nil)
            if XboxIos.shared.vyprselToken(stav: Int32(st)) { throw XboxChyba("AUTH", "state \(st)") }
            if Self.ok(st) {
                let s = XboxIos.shared.stavRelace(json: text)
                if s.jmeno != posledni { posledni = s.jmeno; Self.log("stav relace \(s.jmeno)") }
                if let prenos = s.prenos {
                    let nova = XboxIos.shared.adresaRelace(hostitel: prenos, cesta: cesta)
                    if nova != adresa { adresa = nova; Self.log("relace přesunuta (transferUri)") }
                }
                switch s.krok {
                case 2:
                    Self.log("Xbox připraven"); return
                case 1:
                    if !connectOdeslan {
                        connectOdeslan = true
                        let token = try await XboxUcet.shared.prenosovyToken()
                        let (cs, _) = try await pozadavek("POST", "connect", XboxIos.shared.teloConnect(token: token))
                        if !Self.ok(cs) { throw XboxChyba("AUTH", "connect \(cs)") }
                    }
                case 3:
                    throw XboxChyba(s.chyba, "relace: " + String(s.popis.prefix(60)))
                default:
                    break
                }
            }
            try await pauza(1000)
        }
        throw XboxChyba("TIMEOUT", "stav")
    }

    /// Čekání na odpověď Xboxu na naši nabídku / kandidáty (GET téže cesty).
    private func vymena(_ co: String) async throws -> String {
        let konec = uptimeMs() + Self.vymenaMs
        while uptimeMs() < konec {
            let (st, text) = try await pozadavek("GET", co, nil)
            if st == 200, !text.isEmpty {
                if let o = XboxIos.shared.odpovedVymeny(json: text) { return o }
                if let e = XboxIos.shared.chybaVymeny(json: text) { throw XboxChyba("REFUSED", "\(co): " + String(e.prefix(60))) }
            }
            try await pauza(700)
        }
        throw XboxChyba("TIMEOUT", co)
    }

    // ---------------- WebRTC ----------------

    private static var pripraveno = false

    private func postavit() throws {
        try ziva()
        if !Self.pripraveno {
            Self.pripraveno = true
            _ = RTCInitializeSSL()
            // zvuk ruční a vypnutý: knihovna nesáhne na mikrofon ani na přehrávání
            let a = RTCAudioSession.sharedInstance()
            a.useManualAudio = true
            a.isAudioEnabled = false
        }
        let f = RTCPeerConnectionFactory(encoderFactory: RTCDefaultVideoEncoderFactory(), decoderFactory: RTCDefaultVideoDecoderFactory())
        let volby = RTCPeerConnectionFactoryOptions()
        volby.ignoreCellularNetworkAdapter = true
        volby.ignoreVPNNetworkAdapter = true
        volby.ignoreLoopbackNetworkAdapter = true
        f.setOptions(volby)
        tovarna = f
        let config = RTCConfiguration()
        config.iceServers = []
        config.sdpSemantics = .unifiedPlan
        config.candidateNetworkPolicy = .lowCost
        guard let p = f.peerConnection(with: config, constraints: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil),
                                       delegate: self) else { throw XboxChyba("ICE", "WebRTC") }
        pc = p
        for k in XboxIos.shared.kanaly {
            let d = k.split(separator: "|", maxSplits: 1).map(String.init)
            let c = RTCDataChannelConfiguration()
            c.isOrdered = true
            c.`protocol` = d.count > 1 ? d[1] : ""
            guard let ch = p.dataChannel(forLabel: d[0], configuration: c) else { throw XboxChyba("ICE", "WebRTC") }
            ch.delegate = self
            kanaly[d[0]] = ch
        }
        let audio = RTCRtpTransceiverInit()
        audio.direction = .sendRecv
        _ = p.addTransceiver(of: .audio, init: audio)
        let video = RTCRtpTransceiverInit()
        video.direction = .recvOnly
        _ = p.addTransceiver(of: .video, init: video)
    }

    private func nabidka() async throws {
        guard let p = pc else { throw Zavreno() }
        let omezeni = RTCMediaConstraints(mandatoryConstraints: ["OfferToReceiveAudio": "true", "OfferToReceiveVideo": "true"],
                                          optionalConstraints: nil)
        let popis: RTCSessionDescription = try await withCheckedThrowingContinuation { k in
            p.offer(for: omezeni) { sdp, chyba in
                if let sdp { k.resume(returning: sdp) } else { k.resume(throwing: XboxChyba("ICE", "offer: \(chyba?.localizedDescription ?? "bez odpovědi")")) }
            }
        }
        try ziva()
        let sdp = XboxIos.shared.preferH264(sdp: popis.sdp)
        Self.log(XboxIos.shared.radekNabidky(sdp: sdp))
        try await nastavit(p, RTCSessionDescription(type: .offer, sdp: sdp), mistni: true)

        let (st, _) = try await pozadavek("POST", "sdp", XboxIos.shared.teloNabidky(sdp: sdp))
        guard Self.ok(st) else { throw XboxChyba("REFUSED", "sdp \(st)") }
        guard let odpoved = XboxIos.shared.sdpOdpovedi(vymena: try await vymena("sdp")) else { throw XboxChyba("REFUSED", "sdp odmítnuto") }
        try ziva()
        try await nastavit(p, RTCSessionDescription(type: .answer, sdp: odpoved), mistni: false)
    }

    private func nastavit(_ p: RTCPeerConnection, _ d: RTCSessionDescription, mistni: Bool) async throws {
        let chyba: Error? = await withCheckedContinuation { k in
            if mistni { p.setLocalDescription(d) { k.resume(returning: $0) } } else { p.setRemoteDescription(d) { k.resume(returning: $0) } }
        }
        try ziva()
        if let chyba { throw XboxChyba("REFUSED", (mistni ? "local" : "remote") + " SDP: \(chyba.localizedDescription)") }
    }

    private func ice() async throws {
        // kandidáti se sbírají nejvýš 4 s
        for _ in 0..<40 where !sbiraniHotovo { try await pauza(100) }
        let nase = nasi
        let (st, _) = try await pozadavek("POST", "ice", XboxIos.shared.teloIce(kandidati: nase))
        guard Self.ok(st) else { throw XboxChyba("ICE", "ice \(st)") }
        let jejich = XboxIos.shared.kandidatiXboxu(vymena: try await vymena("ice"))
        guard let p = pc else { throw Zavreno() }
        for c in jejich {
            p.add(RTCIceCandidate(sdp: c.text, sdpMLineIndex: c.index, sdpMid: c.mid)) { _ in }
        }
        Self.log("ICE: naše \(nase.count), Xbox \(jejich.count)")
    }

    fileprivate func iceStav(_ s: RTCIceConnectionState) {
        guard !zavreno else { return }
        switch s {
        case .connected, .completed:
            if iceSpojenoV == 0 {
                iceSpojenoV = uptimeMs()
                Self.log("ICE connected")
                pozdeji(XboxIos.shared.prvniSnimekMs) { [weak self] in
                    guard let self, self.pocty.prijato == 0 else { return }
                    Self.log("po spojení žádný snímek")
                    self.vlastnik?.skoncila(self, "NO_VIDEO")
                }
            }
        case .failed:
            Self.log("ICE failed")
            vlastnik?.skoncila(self, "ICE")
        case .closed:
            vlastnik?.skoncila(self, "KICKED")
        default:
            break
        }
    }

    fileprivate func kandidat(_ c: RTCIceCandidate) {
        nasi.append(XboxIos.Kandidat(mid: c.sdpMid ?? "0", index: c.sdpMLineIndex, text: c.sdp))
    }

    fileprivate func sbiraniKonec() { sbiraniHotovo = true }

    fileprivate func stopa(_ t: RTCRtpTransceiver) {
        guard !zavreno else { return }
        if let v = t.receiver.track as? RTCVideoTrack {
            let r = XboxSnimky(relace: self, pocty: pocty, titulky: titulky)
            prijemce = r
            v.add(r)
        } else {
            t.receiver.track?.isEnabled = false
        }
    }

    // ---------------- datové kanály ----------------

    fileprivate func kanalOtevren(_ jmeno: String) {
        guard jmeno == "message" else { return }
        posliText("message", XboxIos.shared.handshake(id: UUID().uuidString.lowercased()))
    }

    private func posli(_ jmeno: String, _ data: Data) {
        guard !zavreno, let ch = kanaly[jmeno], ch.readyState == .open else { return }
        ch.sendData(RTCDataBuffer(data: data, isBinary: true))
    }

    private func posliText(_ jmeno: String, _ text: String) { posli(jmeno, Data(text.utf8)) }

    private static func bajty(_ b: [KotlinInt]) -> Data { Data(b.map { UInt8(truncatingIfNeeded: $0.intValue) }) }

    fileprivate func prijato(_ jmeno: String, _ data: Data) {
        guard !zavreno else { return }
        let text = String(decoding: data, as: UTF8.self)
        guard jmeno == "message" else {
            if zalogovaneKanaly.insert(jmeno).inserted { Self.log(XboxIos.shared.radekKanalu(jmeno: jmeno, text: text)) }
            return
        }
        guard let z = XboxIos.shared.zprava(text: text) else { return }
        if let r = z.zaznam { Self.log(r) }
        if let o = z.odpoved { posliText("message", o) }
        if z.hotovo { handshakeHotov() }
        if z.konec {
            Self.log("Xbox ukončil spojení po \(XboxIos.shared.minutOd(spojeno: iceSpojenoV, nyni: uptimeMs())) min")
            vlastnik?.skoncila(self, "KICKED")
        }
    }

    /// Po potvrzení handshake: ovladač na chvíli, údaje klienta, zpětná vazba a žádost o obraz.
    private func handshakeHotov() {
        Self.log("handshake")
        let x = XboxIos.shared
        for c in x.ridiciPoHandshake { posliText("control", c) }
        posli("input", Self.bajty(x.metadataKlienta(nyniMs: Double(uptimeMs()))))
        opakovane(prvni: x.zpetnaVazbaMs, kazdych: x.zpetnaVazbaMs) { [weak self] in self?.zpetnaVazba() }
        let ids = (0..<8).map { _ in UUID().uuidString.lowercased() }
        for z in x.zpravyNastaveni(instalace: UUID().uuidString.lowercased(), ids: ids) { posliText("message", z) }
        klicovySnimek()
        opakovane(prvni: x.prvniKlicovyMs, kazdych: x.kontrolaKlicovehoMs) { [weak self] in
            guard let self else { return }
            if x.potrebaKlicoveho(nyni: uptimeMs(), posledniSnimek: self.pocty.posledni, posledniZadost: self.klicovyV) { self.klicovySnimek() }
        }
    }

    private func klicovySnimek() {
        posliText("control", XboxIos.shared.zadostOKlicovySnimek)
        klicovyV = uptimeMs()
    }

    /// Zpráva o zobrazeném snímku – bez ní Xbox usoudí, že se nikdo nedívá, a relaci ukončí.
    private func zpetnaVazba() {
        let posledni = pocty.posledni
        guard posledni > 0 else { return }
        zpetnaVazbaPoradi += 1
        let hodiny = Int64(Date().timeIntervalSince1970 * 1000)
        posli("input", Self.bajty(XboxIos.shared.zpetnaVazba(poradi: zpetnaVazbaPoradi, nyni: uptimeMs(), posledniSnimek: posledni, hodiny: hodiny)))
        zpetnaVazbaOdeslano += 1
        if zpetnaVazbaOdeslano == 1 { Self.log("zpětná vazba snímků zapnuta (každou 1 s)") }
    }

    fileprivate func snimekPrvni() { vlastnik?.prvniSnimek(self) }

    // ---------------- časovače ----------------

    private func pozdeji(_ ms: Int64, _ ukol: @escaping @MainActor () -> Void) {
        casovace.append(Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(ms) * 1_000_000)
            guard let self, !self.zavreno, !Task.isCancelled else { return }
            ukol()
        })
    }

    private func opakovane(prvni: Int64, kazdych: Int64, _ ukol: @escaping @MainActor () async -> Void) {
        casovace.append(Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(prvni) * 1_000_000)
            while let s = self, !s.zavreno, !Task.isCancelled {
                await ukol()
                try? await Task.sleep(nanoseconds: UInt64(kazdych) * 1_000_000)
            }
        })
    }

    // ---------------- konec ----------------

    /// Zavřít relaci (opakovatelné).
    func zavrit() {
        guard !zavreno else { return }
        zavreno = true
        for t in casovace { t.cancel() }
        casovace = []
        if let u = adresa, let p = proud {
            let h = XboxIos.shared.hlavickyRelace(gsToken: p.token)
            Task.detached { _ = await XboxUcet.http("DELETE", u, nil, hlavicky: h) }
        }
        for ch in kanaly.values { ch.delegate = nil; ch.close() }
        kanaly = [:]
        pc?.close()
        pc = nil
        prijemce = nil
        tovarna = nil
        Self.log("relace ukončena (snímků \(pocty.prijato), zpětná vazba \(zpetnaVazbaOdeslano))")
    }
}

// Zpětná volání knihovny WebRTC chodí z jejích vláken – na hlavní vlákno se přechází tady.
extension XboxRelace: RTCPeerConnectionDelegate, RTCDataChannelDelegate {
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didChange stateChanged: RTCSignalingState) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didAdd stream: RTCMediaStream) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didRemove stream: RTCMediaStream) {}
    nonisolated func peerConnectionShouldNegotiate(_ peerConnection: RTCPeerConnection) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceConnectionState) {
        Task { @MainActor in self.iceStav(newState) }
    }
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceGatheringState) {
        if newState == .complete { Task { @MainActor in self.sbiraniKonec() } }
    }
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didGenerate candidate: RTCIceCandidate) {
        Task { @MainActor in self.kandidat(candidate) }
    }
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didRemove candidates: [RTCIceCandidate]) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didOpen dataChannel: RTCDataChannel) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didStartReceivingOn transceiver: RTCRtpTransceiver) {
        Task { @MainActor in self.stopa(transceiver) }
    }

    nonisolated func dataChannelDidChangeState(_ dataChannel: RTCDataChannel) {
        guard dataChannel.readyState == .open else { return }
        let jmeno = dataChannel.label
        Task { @MainActor in self.kanalOtevren(jmeno) }
    }
    nonisolated func dataChannel(_ dataChannel: RTCDataChannel, didReceiveMessageWith buffer: RTCDataBuffer) {
        let jmeno = dataChannel.label
        let data = buffer.data
        Task { @MainActor in self.prijato(jmeno, data) }
    }
}

/// Příjem snímků z WebRTC (vlákno dekodéru): počty, první snímek a předání do čtení titulků jako z PS5.
final class XboxSnimky: NSObject, RTCVideoRenderer {
    private weak var relace: XboxRelace?
    private let pocty: XboxPocty
    private let titulky: TitulkyCteni

    init(relace: XboxRelace, pocty: XboxPocty, titulky: TitulkyCteni) {
        self.relace = relace
        self.pocty = pocty
        self.titulky = titulky
    }

    func setSize(_ size: CGSize) {}

    func renderFrame(_ frame: RTCVideoFrame?) {
        guard let frame else { return }
        let pb: CVPixelBuffer?
        if let cv = frame.buffer as? RTCCVPixelBuffer {
            pb = cv.pixelBuffer
        } else {
            pb = Self.nv12(frame.buffer.toI420())
        }
        guard let pb else { return }
        let n = pocty.snimek(CGSize(width: CVPixelBufferGetWidth(pb), height: CVPixelBufferGetHeight(pb)), uptimeMs())
        if n == 1 {
            XboxUcet.zaznam("první snímek \(CVPixelBufferGetWidth(pb))x\(CVPixelBufferGetHeight(pb))")
            let r = relace
            Task { @MainActor in r?.snimekPrvni() }
        }
        titulky.precist(pb)
        ZaznamSnimku.shared.nabidni(pb)
    }

    /// Snímek z programového dekodéru (I420) → NV12 jako z VideoToolboxu, ať čtení titulků nic nerozlišuje.
    private static func nv12(_ i: RTCI420BufferProtocol) -> CVPixelBuffer? {
        let w = Int(i.width), h = Int(i.height)
        var vysledek: CVPixelBuffer?
        let atributy: [String: Any] = [kCVPixelBufferIOSurfacePropertiesKey as String: [String: Any]()]
        guard CVPixelBufferCreate(kCFAllocatorDefault, w, h, kCVPixelFormatType_420YpCbCr8BiPlanarFullRange,
                                  atributy as CFDictionary, &vysledek) == kCVReturnSuccess, let pb = vysledek else { return nil }
        CVPixelBufferLockBaseAddress(pb, [])
        defer { CVPixelBufferUnlockBaseAddress(pb, []) }
        guard let y = CVPixelBufferGetBaseAddressOfPlane(pb, 0)?.assumingMemoryBound(to: UInt8.self),
              let uv = CVPixelBufferGetBaseAddressOfPlane(pb, 1)?.assumingMemoryBound(to: UInt8.self) else { return nil }
        let ry = CVPixelBufferGetBytesPerRowOfPlane(pb, 0), ruv = CVPixelBufferGetBytesPerRowOfPlane(pb, 1)
        let sy = Int(i.strideY), su = Int(i.strideU), sv = Int(i.strideV)
        for r in 0..<h { memcpy(y + r * ry, i.dataY + r * sy, w) }
        let cw = (w + 1) / 2
        for r in 0..<((h + 1) / 2) {
            let radek = uv + r * ruv, u = i.dataU + r * su, v = i.dataV + r * sv
            for c in 0..<cw { radek[2 * c] = u[c]; radek[2 * c + 1] = v[c] }
        }
        return pb
    }
}
