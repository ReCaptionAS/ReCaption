package cz.recaption.core

/**
 * Výpadky obrazu z konzole a jejich nejpravděpodobnější příčina (28. 11. 2026, přání majitele – hlášení D5Z5-4GNZ,
 * B2NM-H5BN, GE2Z-763R: opakované krátké výpadky vždy na Wi-Fi 2,4 GHz, často hned po zhasnutí displeje telefonu;
 * appka se obnovila sama, ale hráč nevěděl proč).
 *
 * Služba sem zapíše jen událost výpadku ([event] – data z konzole přestala chodit, obraz se zastavil, nebo flapping),
 * nic za snímek. Stav se ptá [causes] (stavový řádek na Domů a do TV, každé ~2 s) – projde nejvýš pár časů.
 * Upozornění je jen při skutečných potížích: aspoň [MIN_EVENTS] výpadky za [WINDOW_MS], nebo jeden flapping;
 * zmizí, když za posledních [WINDOW_MS] už nejsou (bez flappingu jsou aspoň dva). Bez konkrétní příčiny nic.
 *
 * Pásmo Wi-Fi TV LG / Samsung zjistit nejde (webOS `connectionmanager/getStatus` a Tizen `systeminfo` WIFI_NETWORK
 * hlásí jen kabel / Wi-Fi, SSID a sílu signálu, frekvenci ne), PS5 pásmo nehlásí vůbec.
 */
class NetTrouble {
    enum class Cause { SCREEN_OFF, WIFI_24 }

    private class Event(val at: Long, val screenOff: Boolean, val net: Ps5.Net, val flap: Boolean)

    private val events = ArrayDeque<Event>()

    /** Výpadek obrazu: kdy, jestli byl displej zhasnutý, na jaké síti, jestli šlo o opakované krátké výpadky (flapping). */
    @Synchronized fun event(now: Long, screenOff: Boolean, net: Ps5.Net, flap: Boolean = false) {
        // týž výpadek hlásí víc míst (data nechodí + obraz stojí) – blízké události jen jedna, flapping se doplní
        val last = events.lastOrNull()
        if (last != null && now - last.at < SAME_MS) {
            if (flap && !last.flap) { events.removeLast(); events.addLast(Event(last.at, last.screenOff || screenOff, net, true)) }
            return
        }
        events.addLast(Event(now, screenOff, net, flap))
        prune(now)
    }

    @Synchronized fun reset() = events.clear()

    /**
     * Příčiny k ukázání (nejdřív ta, se kterou jde hned něco udělat). [handheld] = telefon/tablet (displej se týká jen jich),
     * [keepScreenOn] = zapnutá volba Nezhasínat displej (pak displej příčinou být nemůže).
     */
    @Synchronized fun causes(now: Long, handheld: Boolean, keepScreenOn: Boolean): List<Cause> {
        prune(now)
        if (events.isEmpty()) return emptyList()
        if (events.size < MIN_EVENTS && events.none { it.flap }) return emptyList()
        val out = ArrayList<Cause>(2)
        // většina výpadků se zhasnutým displejem (D5Z5-4GNZ: začaly hned po zhasnutí)
        if (handheld && !keepScreenOn && events.count { it.screenOff } * 2 >= events.size) out += Cause.SCREEN_OFF
        if (events.last().net == Ps5.Net.WIFI_24) out += Cause.WIFI_24
        return out
    }

    private fun prune(now: Long) {
        while (events.isNotEmpty() && now - events.first().at > WINDOW_MS) events.removeFirst()
    }

    companion object {
        const val WINDOW_MS = 10 * 60_000L
        const val MIN_EVENTS = 2
        const val SAME_MS = 5_000L
    }
}
