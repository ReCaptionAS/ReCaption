package cz.recaption

import android.content.Context
import cz.recaption.core.AtvAction
import cz.recaption.core.AtvPhase

/**
 * Varianta appky „box“ nemá ADB knihovnu (dadb) kvůli Play Protectu (1.3.1, navrhy/ v soukromém repu) –
 * nahrání ReCaptionu do Android TV přes ladění po síti dělá appka v telefonu (varianta „telefon“,
 * src/telefon má skutečnou implementaci). Tlačítko je v téhle variantě schované (MainActivity), tahle
 * třída je jen pro jistotu, ať appka sama od sebe nespadne, kdyby se k ní přesto dostala.
 */
class AtvInstaller(@Suppress("UNUSED_PARAMETER") context: Context) {
    class Result(val action: AtvAction, val version: String, val launched: Boolean, val model: String?)
    var phoneKey: String? = null
    var displayHost: String? = null
    fun cancel() {}
    fun run(address: String, progress: (AtvPhase, Float?) -> Unit): Result =
        throw UnsupportedOperationException("nahrání do Android TV neumí tahle varianta appky (box)")
}
