package cz.recaption.core

/**
 * QR platba pro dobrovolný příspěvek „Podpořit ReCaption ☕“ (čtvereček v TV a na Android TV / boxu).
 * Lidé čtvereček skenují v aplikaci banky, proto v něm není odkaz na stránku, ale rovnou platba:
 *  - česká QR platba (SPD, Česká bankovní asociace) na korunový účet – čeština,
 *  - PAY by square (Slovenská banková asociace, verze 1.2.0) na účet v eurech – slovenština,
 *  - evropská QR platba (EPC „GiroCode“, SEPA) na účet v eurech – ostatní jazyky (banky v eurozóně).
 * Částka v kódu není, dárce ji zadá sám. Stejné kódy jako obrázky na webu (`ReCaption-data/ci/qr-platba.py`).
 * Čistý Kotlin bez java.* (překládá se i pro iPhone).
 */
object SupportPayment {
    const val IBAN_CZK = "CZ9230300000002329017034"
    const val IBAN_EUR = "CZ7030300000002329017042"
    const val BIC = "AIRACZPP"
    const val MESSAGE = "ReCaption"
    /** Jméno příjemce – PAY by square 1.2.0 ho vyžaduje (ověření příjemce v bankách). */
    const val BENEFICIARY = "Bohuslav Chlubna"

    /** Text čtverečku podle jazyka aplikace: čeština = česká QR platba, slovenština = PAY by square, jinak EPC (eura). */
    fun qrText(uiLang: Lang): String = when (uiLang) {
        Lang.CS -> spd()
        Lang.SK -> bySquare()
        else -> epc()
    }

    /** Evropská QR platba (EPC069-12, verze 002, SEPA převod); částku zadá dárce. */
    fun epc(): String = listOf("BCD", "002", "1", "SCT", BIC, BENEFICIARY, IBAN_EUR, "", "", "", MESSAGE).joinToString("\n")

    /** Česká QR platba (Short Payment Descriptor). */
    fun spd(): String = "SPD*1.0*ACC:$IBAN_CZK*CC:CZK*MSG:${MESSAGE.uppercase()}"

    /** PAY by square: pole oddělená tabulátorem, CRC32, LZMA1 (lc 3, lp 0, pb 2), base32hex. */
    fun bySquare(): String {
        val fields = listOf(
            "",          // id dokladu
            "1",         // počet plateb
            "1",         // platební příkaz
            "",          // částka – zadá dárce
            "EUR",
            "",          // splatnost
            "", "", "",  // variabilní, konstantní, specifický symbol
            "",          // reference
            MESSAGE,     // poznámka pro příjemce
            "1",         // počet účtů
            IBAN_EUR,
            BIC,
            "0",         // trvalý příkaz
            "0",         // inkaso
            BENEFICIARY, // jméno příjemce (od verze 1.2.0 povinné)
            "", "",      // adresa příjemce
        )
        val data = fields.joinToString("\t").encodeToByteArray()
        val crc = crc32(data)
        val whole = ByteArray(4 + data.size)
        for (i in 0 until 4) whole[i] = (crc ushr (8 * i)).toByte()
        data.copyInto(whole, 4)
        val packed = Lzma1.compress(whole)
        // hlavička: typ 0 (PAY) | verze 2 (1.2.0), typ dokladu 0 | rezerva 0; pak délka nezabalených dat (little-endian)
        val bytes = ByteArray(4 + packed.size)
        bytes[0] = 0x02; bytes[1] = 0x00
        bytes[2] = (whole.size and 0xFF).toByte(); bytes[3] = (whole.size ushr 8).toByte()
        packed.copyInto(bytes, 4)
        return base32hex(bytes)
    }

    private const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUV"

    internal fun base32hex(bytes: ByteArray): String {
        val sb = StringBuilder()
        var buf = 0; var bits = 0
        for (b in bytes) {
            buf = (buf shl 8) or (b.toInt() and 0xFF); bits += 8
            while (bits >= 5) { bits -= 5; sb.append(ALPHABET[(buf ushr bits) and 31]) }
            buf = buf and ((1 shl bits) - 1)
        }
        if (bits > 0) sb.append(ALPHABET[(buf shl (5 - bits)) and 31])
        return sb.toString()
    }

    internal fun crc32(data: ByteArray): Int {
        var c = -1
        for (b in data) {
            c = c xor (b.toInt() and 0xFF)
            repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        }
        return c.inv()
    }
}

/**
 * Nejjednodušší kodér LZMA1 (raw, bez hlavičky): jen literály a značka konce. Data jsou pár desítek bajtů,
 * komprese tu nehraje roli – stačí platný proud, který rozbalí každý dekodér (lc 3, lp 0, pb 2).
 */
internal object Lzma1 {
    private class Enc {
        val out = ArrayList<Byte>()
        var low = 0L; var range = 0xFFFFFFFFL; var cache = 0; var cacheSize = 1L

        fun shiftLow() {
            if (low < 0xFF000000L || low > 0xFFFFFFFFL) {
                val carry = (low ushr 32).toInt()
                var temp = cache
                do { out.add(((temp + carry) and 0xFF).toByte()); temp = 0xFF } while (--cacheSize != 0L)
                cache = ((low ushr 24) and 0xFF).toInt()
            }
            cacheSize++
            low = (low and 0x00FFFFFFL) shl 8
        }

        fun bit(probs: IntArray, i: Int, b: Int) {
            val p = probs[i]
            val bound = (range ushr 11) * p
            if (b == 0) { range = bound; probs[i] = p + ((2048 - p) ushr 5) }
            else { low += bound; range -= bound; probs[i] = p - (p ushr 5) }
            while (range < 0x1000000L) { range = range shl 8; shiftLow() }
        }

        fun direct(value: Int, count: Int) {
            for (k in count - 1 downTo 0) {
                range = range ushr 1
                if ((value ushr k) and 1 != 0) low += range
                while (range < 0x1000000L) { range = range shl 8; shiftLow() }
            }
        }

        fun tree(probs: IntArray, base: Int, bits: Int, sym: Int) {
            var m = 1
            for (k in bits - 1 downTo 0) { val b = (sym ushr k) and 1; bit(probs, base + m, b); m = (m shl 1) or b }
        }

        fun reverseTree(probs: IntArray, bits: Int, sym: Int) {
            var m = 1; var s = sym
            repeat(bits) { val b = s and 1; bit(probs, m, b); m = (m shl 1) or b; s = s ushr 1 }
        }

        fun flush() { repeat(5) { shiftLow() } }
    }

    fun compress(data: ByteArray): ByteArray {
        val e = Enc()
        fun probs(n: Int) = IntArray(n) { 1024 }
        val isMatch = probs(12 * 4); val isRep = probs(12)
        val literal = probs(0x300 * 8)
        val lenChoice = probs(1); val lenLow = probs(4 * 8)
        val posSlot = probs(4 * 64); val align = probs(16)
        var prev = 0
        for ((pos, b) in data.withIndex()) {
            // stav zůstává 0 (literál po literálu)
            e.bit(isMatch, pos and 3, 0)
            e.tree(literal, 0x300 * (prev ushr 5), 8, b.toInt() and 0xFF)
            prev = b.toInt() and 0xFF
        }
        // značka konce: shoda s délkou 2 a vzdáleností 0xFFFFFFFF
        val posState = data.size and 3
        e.bit(isMatch, posState, 1)
        e.bit(isRep, 0, 0)
        e.bit(lenChoice, 0, 0)
        e.tree(lenLow, posState * 8, 3, 0)
        e.tree(posSlot, 0, 6, 63)
        e.direct(0x3FFFFFF, 26)
        e.reverseTree(align, 4, 15)
        e.flush()
        return e.out.toByteArray()
    }
}
