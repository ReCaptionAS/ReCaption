// iPhone jako pomocník přihlášení pro ReCaption TV (díl 7, 26. 11. 2026): stránka z TV otevře v iPhonu odkaz
// `recaption://login?h=…&p=…&k=…&l=…` (PhoneLogin.appLink), aplikace přihlásí 🔵 účet u Sony a pošle ho TV stejně jako
// pomocník v telefonu s Androidem (LoginClient.send: POST `account=…&name=…&app=1` na `/p/<klíč>`). Rozbor odkazu je
// společný s Androidem – přijme jen adresu z domácí sítě, ať cizí stránka nemůže nechat účet poslat do internetu.
package cz.recaption.ios

import cz.recaption.core.PhoneLogin

object PrihlaseniBridge {
    /** Odkaz z TV → "adresa|port|klíč|jazyk" (jazyk může být prázdný); null = cizí nebo neplatný odkaz. */
    fun odkaz(link: String): String? {
        val t = PhoneLogin.parseAppLink(link) ?: return null
        val jazyk = PhoneLogin.langFromAppLink(link)?.code ?: ""
        return "${t.host}|${t.port}|${t.key}|$jazyk"
    }

    /** Cesta stránky TV pro [klic] („/p/…“). */
    fun cesta(klic: String): String = PhoneLogin.path(klic)

    /** Tělo požadavku s účtem pro TV (číslo účtu v base64 jako `Ps5Auth.Ucet.id`, jméno = Online ID). */
    fun telo(id: String, jmeno: String): String =
        PhoneLogin.form(mapOf("account" to id, "name" to PhoneLogin.cleanName(jmeno), "app" to "1"))
}
