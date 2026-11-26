package cz.recaption

import android.content.Context
import cz.recaption.core.LgAction
import cz.recaption.core.LgPhase

/**
 * Varianta appky „box“ nemá SSH knihovnu (JSch) kvůli Play Protectu (1.3.1, navrhy/ v soukromém repu) –
 * nahrání ReCaptionu do TV LG dělá appka v telefonu (varianta „telefon“, src/telefon má skutečnou
 * implementaci). Tlačítko „Nahrát do TV LG“ je v téhle variantě schované (MainActivity), tahle třída
 * je jen pro jistotu, ať appka sama od sebe nespadne, kdyby se k ní přesto dostala.
 */
class LgInstaller(@Suppress("UNUSED_PARAMETER") context: Context) {
    class Result(val action: LgAction, val version: String, val launched: Boolean)
    fun cancel() {}
    fun run(ipText: String, passphrase: String, repair: Boolean, progress: (LgPhase) -> Unit): Result =
        throw UnsupportedOperationException("nahrání do TV LG neumí tahle varianta appky (box)")
}
