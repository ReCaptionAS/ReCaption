// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Úprava hodnot do záznamu: adresy jen zkráceně, žádné klíče. */
object RpRedact {
    /** IPv4 jen s posledním číslem („…20“), jiné jméno jen prvními 3 znaky. */
    fun ip(ip: String): String {
        val p = ip.split('.')
        return if (p.size == 4 && p.all { it.toIntOrNull() != null }) "…" + p[3] else ip.take(3) + "…"
    }
}
