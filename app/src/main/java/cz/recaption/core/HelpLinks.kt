package cz.recaption.core

/**
 * Stránky s pomocí krok za krokem (složka `pomoc` v repozitáři na GitHubu). Vedou na ně čtverečky
 * a tlačítka v aplikaci. Na nich je hlavní odkaz na registraci / návod LG, Sony, Samsungu… a pod
 * ním záložní odkazy a co hledat. Když výrobce stránku přesune, opraví se odkaz ve složce `pomoc`
 * a aplikace se měnit nemusí. Fungují v jakémkoli telefonu, i v iPhonu (jen webová stránka).
 */
object HelpLinks {
    /**
     * Stránky ze složky `pomoc` – od 1.00-rc2 na Cloudflare Pages (`recaption.pages.dev`, přání majitele: v odkazech pro hráče
     * nemá být GitHub; nahrává `.github/workflows/pomoc.yml`), do 1.00-rc1 GitHub Pages – obyčejný web bez přihlášení.
     * Dřív github.com/…/blob/…: telefon s aplikací GitHub ji otevřel v ní a ta chtěla přihlášení.
     */
    const val BASE = "https://recaption.pages.dev/"

    /**
     * Jazyk aplikace ([Lang.code]) pro odkazy na návody (od 27. 11. 2026, web v 11 jazycích): nastavuje ho Android
     * (`Prefs.uiLang`) při každém čtení jazyka. null (PC, iPhone, starší chování) = adresa jako dřív, jazyk zvolí web sám.
     */
    @Volatile var lang: String? = null

    /** Jazyky, ve kterých má web přeložené návody (složka `pomoc/<kód>/`); čeština je v kořeni, ostatní jazyky anglicky (`en/`). */
    val GUIDE_LANGS = setOf("en", "sk", "pl", "de")

    val LG_ACCOUNT get() = page("lg", "ucet")
    val PS5_PREP get() = page("ps5", "ucet")
    val ANDROID_TV get() = page("android-tv")
    val PHONE get() = page("telefon")
    val SAMSUNG get() = page("samsung")
    /** Stažení Apps2Samsung (hlavní odkaz + F-Droid, Obtainium, stránka vydání). */
    val SAMSUNG_INSTALLER get() = page("samsung", "apps2samsung")
    /** Pevná adresa telefonu (rezervace v routeru) – Host PC IP v TV se pak nemusí měnit (od 1.4.5). */
    val SAMSUNG_FIXED_IP get() = page("samsung", "pevna-adresa")
    /** Záloha bez telefonu s Androidem: Tizen Studio v počítači. */
    val SAMSUNG_PC get() = page("samsung", "pocitac")
    val XBOX get() = page("xbox")
    /**
     * Dobrovolná podpora vývoje (řádek dole na Domů a čtvereček v TV, od ReCaptionu 1.00): krátká adresa, která přesměruje
     * na stránku s příspěvkem (QR platba převodem) – cíl se mění jen v `pomoc/kafe.html`, bez nového APK.
     */
    val SUPPORT = BASE + "kafe.html"
    /** Licence a poděkování (pomoc/licence.md): AGPL-3.0, zdrojový kód, původní spojení a další. */
    val LICENCE get() = page("licence")
    /** Stránka ReCaptionu na Facebooku (od 1.0.7, přání majitele) – Domů a stránka nastavení z TV. */
    const val FACEBOOK = "https://www.facebook.com/ReCaptionTV"
    /**
     * iPhone: zkratka „ReCaption“ (Sdílet na stránce „redirect“ → adresa jde do TV bez kopírování). Stránka si z odkazu
     * `?tv=` zapamatuje stránku TV a s `?u=` na ni adresu „redirect“ přepošle (`pomoc/zkratka.md`, od 0.97.63).
     */
    val IPHONE_SHORTCUT = BASE + "zkratka.html"

    /**
     * Návod [name] (bez .html) s kotvou [anchor] v jazyce [l]: čeština `…/lg.html?lang=cs`, přeložené `…/de/lg.html?lang=de`,
     * ostatní `…/en/lg.html?lang=hu` (`?lang=` si web zapamatuje – úvodní stránka a průvodce pak jsou v jazyce aplikace).
     * Bez jazyka adresa jako do 1.4 (`…/lg.html`, web vybere jazyk podle prohlížeče).
     */
    fun page(name: String, anchor: String? = null, l: String? = lang): String {
        val dir = when (l) { null, "cs" -> ""; in GUIDE_LANGS -> "$l/"; else -> "en/" }
        return BASE + dir + name + ".html" + (l?.let { "?lang=$it" } ?: "") + (anchor?.let { "#$it" } ?: "")
    }
}
