// Přihlášení účtem PlayStation (díl 2, viz ios/CTI-ME.md). ASWebAuthenticationSession tu nejde použít – Sony
// po přihlášení přesměruje na SVOJI doménu (remoteplay.dl.playstation.net), ne na jednu, kterou bychom si mohli
// nárokovat jako callback. Místo toho PrihlaseniView (WKWebView), který si tu adresu jen přečte z navigace a dál
// ji nenačítá. Stejný klient a stejné dva kroky jako core/PsnAuth.kt na Androidu, jen síťová volání ve Swiftu
// (business logika – kód z adresy, token z JSON, jméno účtu – zůstává ve sdílené core/Ps5.kt a core/PhoneLogin.kt
// přes Jadro, ať se neliší od Androidu).

import Foundation
import UIKit
import WebKit
import Jadro

enum Ps5Auth {
    private static let clientId = "ba495a24-818c-472b-b12d-ff231c1b5745"
    private static let clientSecret = "mvaiZkRsAsI1IBkY"
    /// Adresa, na kterou Sony po přihlášení přesměruje – stejná jako na Androidu (core/PsnAuth.REDIRECT).
    static let redirect = "https://remoteplay.dl.playstation.net/remoteplay/redirect"
    private static let tokenUrl = "https://auth.api.sonyentertainmentnetwork.com/2.0/oauth/token"

    static var prihlasovaciUrl: URL {
        URL(string:
            "https://auth.api.sonyentertainmentnetwork.com/2.0/oauth/authorize" +
            "?service_entity=urn:service-entity:psn&response_type=code&client_id=\(clientId)" +
            "&redirect_uri=\(redirect)&scope=psn:clientapp&request_locale=en_US&ui=pr&service_logo=ps" +
            "&layout_type=popup&smcid=remoteplay&prompt=always&PlatformPrivacyWs1=minimal&"
        )!
    }

    /// Účet pro ReCaption: [id] je zakódované číslo účtu (base64, 8 bajtů – co chce pl_regist_start), [jmeno] je Online ID.
    struct Ucet { let id: String; let jmeno: String }

    enum Chyba: Error { case sit, odpoved }

    /// Vymění jednorázový kód (z [Ps5Auth.redirect]) za účet. Volá se z hlavního vlákna, dokončení přijde taky na něm.
    static func ucet(proKod kod: String, dokonceno: @escaping (Result<Ucet, Chyba>) -> Void) {
        let auth = "Basic " + Data("\(clientId):\(clientSecret)".utf8).base64EncodedString()
        var req = URLRequest(url: URL(string: tokenUrl)!)
        req.httpMethod = "POST"
        req.timeoutInterval = 10
        req.setValue(auth, forHTTPHeaderField: "Authorization")
        req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        let kodovany = kod.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? kod
        req.httpBody = Data("grant_type=authorization_code&code=\(kodovany)&redirect_uri=\(redirect)&".utf8)

        URLSession.shared.dataTask(with: req) { data, odpoved, chyba in
            guard chyba == nil, (odpoved as? HTTPURLResponse)?.statusCode == 200,
                  let data, let json = String(data: data, encoding: .utf8),
                  let token = ReCaptionJadro.shared.ps5AccessToken(json: json) else {
                hotovo(chyba == nil ? .odpoved : .sit, dokonceno); return
            }
            druhyKrok(token: token, auth: auth, dokonceno: dokonceno)
        }.resume()
    }

    private static func druhyKrok(token: String, auth: String, dokonceno: @escaping (Result<Ucet, Chyba>) -> Void) {
        let kodovany = token.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? token
        var req = URLRequest(url: URL(string: "\(tokenUrl)/\(kodovany)")!)
        req.timeoutInterval = 10
        req.setValue(auth, forHTTPHeaderField: "Authorization")

        URLSession.shared.dataTask(with: req) { data, odpoved, chyba in
            guard chyba == nil, (odpoved as? HTTPURLResponse)?.statusCode == 200,
                  let data, let json = String(data: data, encoding: .utf8),
                  let id = ReCaptionJadro.shared.ps5AccountId(userInfoJson: json) else {
                hotovo(chyba == nil ? .odpoved : .sit, dokonceno); return
            }
            let jmeno = ReCaptionJadro.shared.ps5AccountName(userInfoJson: json)
            DispatchQueue.main.async { dokonceno(.success(Ucet(id: id, jmeno: jmeno))) }
        }.resume()
    }

    private static func hotovo(_ chyba: Chyba, _ dokonceno: @escaping (Result<Ucet, Chyba>) -> Void) {
        DispatchQueue.main.async { dokonceno(.failure(chyba)) }
    }
}

/// Stránka přihlášení Sony: WKWebView, který si adresu přesměrování jen přečte (dál ji nenačítá – tam žádná
/// stránka není). Před otevřením smaže cookies a úložiště WebView (jako na Androidu), ať se nepoužije potichu
/// naposledy přihlášený (často herní) účet.
final class PrihlaseniView: UIViewController, WKNavigationDelegate {
    var naKod: ((String) -> Void)?
    var naZruseni: (() -> Void)?
    /// „Otevřít v prohlížeči“ – okno se zavře a přihlášení pokračuje ve výchozím prohlížeči (PrihlaseniSony.swift)
    var naProhlizec: (() -> Void)?
    private var webView: WKWebView!
    /// adresa právě otevřené stránky (jen doména), ať je vidět, že je to stránka Sony
    private let adresa = UILabel()
    private var hotovo = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        let zavrit = UIButton(type: .system)
        zavrit.setTitle(Texty.t("ps5_zavrit"), for: .normal)
        zavrit.setTitleColor(.white, for: .normal)
        zavrit.addTarget(self, action: #selector(zrusit), for: .touchUpInside)
        zavrit.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(zavrit)

        let prohlizec = UIButton(type: .system)
        prohlizec.setTitle(Texty.t("ps_otevrit_prohlizec"), for: .normal)
        prohlizec.setTitleColor(UIColor(red: 242 / 255, green: 193 / 255, blue: 78 / 255, alpha: 1), for: .normal)
        prohlizec.addTarget(self, action: #selector(doProhlizece), for: .touchUpInside)
        prohlizec.translatesAutoresizingMaskIntoConstraints = false
        prohlizec.isHidden = naProhlizec == nil
        view.addSubview(prohlizec)

        adresa.textColor = UIColor(white: 0.7, alpha: 1)
        adresa.font = .preferredFont(forTextStyle: .footnote)
        adresa.lineBreakMode = .byTruncatingMiddle
        adresa.text = "🔒 " + (Ps5Auth.prihlasovaciUrl.host ?? "")
        adresa.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(adresa)

        let store = WKWebsiteDataStore.nonPersistent()
        let konfig = WKWebViewConfiguration()
        konfig.websiteDataStore = store
        webView = WKWebView(frame: .zero, configuration: konfig)
        webView.navigationDelegate = self
        webView.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(webView)

        NSLayoutConstraint.activate([
            zavrit.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor, constant: 8),
            zavrit.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 16),
            prohlizec.centerYAnchor.constraint(equalTo: zavrit.centerYAnchor),
            prohlizec.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -16),
            adresa.topAnchor.constraint(equalTo: zavrit.bottomAnchor, constant: 4),
            adresa.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 16),
            adresa.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -16),
            webView.topAnchor.constraint(equalTo: adresa.bottomAnchor, constant: 6),
            webView.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            webView.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            webView.bottomAnchor.constraint(equalTo: view.bottomAnchor),
        ])

        webView.load(URLRequest(url: Ps5Auth.prihlasovaciUrl))
    }

    @objc private func doProhlizece() {
        hotovo = true
        naProhlizec?()   // okno zavře SwiftUI (vazba sheetu)
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) {
        adresa.text = "🔒 " + (webView.url?.host ?? "")
    }

    @objc private func zrusit() {
        naZruseni?()
        dismiss(animated: true)
    }

    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        let adresa = navigationAction.request.url?.absoluteString ?? ""
        guard !hotovo, adresa.hasPrefix(Ps5Auth.redirect),
              let kod = ReCaptionJadro.shared.ps5AuthCode(textNeboUrl: adresa) else {
            decisionHandler(.allow); return
        }
        hotovo = true
        decisionHandler(.cancel)
        naKod?(kod)
        dismiss(animated: true)
    }
}
