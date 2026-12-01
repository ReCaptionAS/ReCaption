// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Čtení SPS a prvního řezu podle norem H.264 / H.265 (díl 4, § 6.5, § 7) – jen to, co potřebuje kontrola referencí. */
class RpSliceReader(val h265: Boolean) {
    enum class Type { I, P, UNKNOWN }
    /** refBack = `ref` z díl 4 § 6.5 (null = neznámý). */
    class Slice(val type: Type, val refBack: Int?)

    /** Délka frame_num (H.264) / pic_order_cnt_lsb (H.265) v bitech. */
    private var frameNumBits = 4

    private class Bits(private val b: ByteArray) {
        private var pos = 0
        fun bit(): Int { if (pos >= b.size * 8) throw IndexOutOfBoundsException(); val v = (b[pos ushr 3].toInt() ushr (7 - (pos and 7))) and 1; pos++; return v }
        fun u(n: Int): Int { var v = 0; repeat(n) { v = (v shl 1) or bit() }; return v }
        fun ue(): Int { var z = 0; while (bit() == 0) { z++; if (z > 31) throw IllegalStateException() }; return ((1 shl z) - 1) + u(z) }
        fun skip(n: Int) { repeat(n) { bit() } }
    }

    /** NAL za startovním kódem 00 00 00 01 (hledá se v prvních 64 B), bez bajtů proti napodobení. */
    private fun nal(data: ByteArray, from: Int = 0): Pair<Int, ByteArray>? {
        var s = -1
        var i = from
        while (i + 4 <= data.size && i < from + 64) {
            if (data[i].toInt() == 0 && data[i + 1].toInt() == 0 && data[i + 2].toInt() == 0 && data[i + 3].toInt() == 1) { s = i + 4; break }
            i++
        }
        if (s < 0 || s >= data.size) return null
        var e = s
        while (e + 4 <= data.size && !(data[e].toInt() == 0 && data[e + 1].toInt() == 0 && data[e + 2].toInt() == 0 && data[e + 3].toInt() == 1)) e++
        if (e + 4 > data.size) e = data.size
        val out = java.io.ByteArrayOutputStream()
        var zeros = 0
        for (j in s until e) {
            val v = data[j].toInt() and 0xFF
            if (zeros >= 2 && v == 3) { zeros = 0; continue }
            out.write(v)
            zeros = if (v == 0) zeros + 1 else 0
        }
        return s to out.toByteArray()
    }

    /** SPS z hlavičky videa; false = nepovedlo se (platí výchozí hodnota). U H.265 se SPS nečte (díl 4 § 7, O28). */
    fun header(videoHeader: ByteArray): Boolean {
        if (h265) return true
        var from = 0
        while (true) {
            val (start, n) = nal(videoHeader, from) ?: return false
            from = start
            try {
                if ((n[0].toInt() and 0x1f) == 7) return sps264(n)
            } catch (_: Exception) { return false }
        }
    }

    private fun sps264(n: ByteArray): Boolean {
        val r = Bits(n.copyOfRange(1, n.size))
        val profile = r.u(8); r.skip(16)
        r.ue()
        if (profile in setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            if (r.ue() == 3) r.skip(1)
            r.ue(); r.ue(); r.skip(1)
            if (r.bit() == 1) return false        // seq_scaling_matrix_present_flag
        }
        val l = r.ue()
        if (l > 12) return false
        frameNumBits = l + 4
        return true
    }

    /** null = řez nejde přečíst (kontrola se nedělá). */
    fun slice(frame: ByteArray): Slice? = try { if (h265) slice265(frame) else slice264(frame) } catch (_: Exception) { null }

    private fun slice264(frame: ByteArray): Slice? {
        val (_, n) = nal(frame) ?: return null
        val nalType = n[0].toInt() and 0x1f
        if (nalType != 1 && nalType != 5) return Slice(Type.UNKNOWN, null)
        val r = Bits(n.copyOfRange(1, n.size))
        r.ue()
        val st = r.ue()
        val type = when (st) { 0, 5 -> Type.P; 2, 7 -> Type.I; else -> Type.UNKNOWN }
        if (nalType != 1 || type != Type.P) return Slice(type, null)
        r.ue()                                    // pic_parameter_set_id
        r.skip(frameNumBits)                      // frame_num
        if (r.bit() == 1) r.ue()                  // num_ref_idx_active_override_flag (+ hodnota, O15)
        var ref = 0
        if (r.bit() == 1) {                       // ref_pic_list_modification_flag_l0
            var items = 0
            while (true) {
                val idc = r.ue()
                if (idc == 3) break
                if (idc > 3 || items >= 3) return null
                val v = r.ue()
                if (idc == 0) ref = v
                items++
            }
        }
        return Slice(Type.P, ref)
    }

    /** H.265: jen typ řezu (kvůli volitelnému automatickému IDR); reference se nekontroluje (díl 4 § 7, O28). */
    private fun slice265(frame: ByteArray): Slice? {
        val (_, n) = nal(frame) ?: return null
        val nalType = (n[0].toInt() ushr 1) and 0x3f
        if (nalType == 19 || nalType == 20) return Slice(Type.I, null)
        if (nalType != 1) return Slice(Type.UNKNOWN, null)
        val r = Bits(n.copyOfRange(2, n.size))
        if (r.bit() != 1) return null             // jen první segment snímku
        r.ue()                                    // slice_pic_parameter_set_id
        val type = when (r.ue()) { 1 -> Type.P; 2 -> Type.I; else -> Type.UNKNOWN }
        return Slice(type, null)
    }
}
