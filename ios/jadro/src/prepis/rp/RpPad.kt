// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Typ ovladače hlášený konzoli (díl 7, § 7). */
enum class RpPadType(val wire: Int) { DUALSHOCK4(2), DUALSENSE(6) }

/** Bity tlačítek (díl 7, § 1) – pořadí určuje i pořadí událostí. */
object RpPadButton {
    const val CROSS = 1 shl 0; const val CIRCLE = 1 shl 1; const val SQUARE = 1 shl 2; const val TRIANGLE = 1 shl 3
    const val LEFT = 1 shl 4; const val RIGHT = 1 shl 5; const val UP = 1 shl 6; const val DOWN = 1 shl 7
    const val L1 = 1 shl 8; const val R1 = 1 shl 9; const val L3 = 1 shl 10; const val R3 = 1 shl 11
    const val OPTIONS = 1 shl 12; const val CREATE = 1 shl 13; const val TOUCHPAD = 1 shl 14; const val PS = 1 shl 15
}

/** Dotyk prstu: id 0..127, x 0..1919, y 0..941. */
data class RpTouch(val id: Int, val x: Int, val y: Int)

/** Úplný stav ovladače (díl 7, § 1). Y páček dolů kladně. Rovnost podle § 1 dává [sameAs]. */
data class RpPadState(
    val buttons: Int = 0, val l2: Int = 0, val r2: Int = 0,
    val leftX: Int = 0, val leftY: Int = 0, val rightX: Int = 0, val rightY: Int = 0,
    val touches: List<RpTouch?> = listOf(null, null),
    val gyroX: Float = 0f, val gyroY: Float = 0f, val gyroZ: Float = 0f,
    val accelX: Float = 0f, val accelY: Float = 1f, val accelZ: Float = 0f,
    val orientX: Float = 0f, val orientY: Float = 0f, val orientZ: Float = 0f, val orientW: Float = 1f,
) {
    private fun f(a: Float, b: Float) = kotlin.math.abs(a - b) <= 1e-7f
    private fun touch(i: Int): RpTouch? = touches.getOrNull(i)

    fun sameMotion(o: RpPadState): Boolean = leftX == o.leftX && leftY == o.leftY && rightX == o.rightX && rightY == o.rightY &&
        f(gyroX, o.gyroX) && f(gyroY, o.gyroY) && f(gyroZ, o.gyroZ) && f(accelX, o.accelX) && f(accelY, o.accelY) &&
        f(accelZ, o.accelZ) && f(orientX, o.orientX) && f(orientY, o.orientY) && f(orientZ, o.orientZ) && f(orientW, o.orientW)

    fun sameAs(o: RpPadState): Boolean = (buttons and 0xFFFF) == (o.buttons and 0xFFFF) && l2 == o.l2 && r2 == o.r2 &&
        sameMotion(o) && (0..1).all { i -> val a = touch(i); val b = o.touch(i); if (a == null || b == null) a == b else a == b }

    companion object { val IDLE = RpPadState() }
}

/** Přidělování id dotyků (díl 7, § 1): počítadlo & 0x7f, první volné místo; třetí prst se nepřijme. */
class RpPadTouches {
    private var next = 0
    fun down(s: RpPadState, x: Int, y: Int): Pair<RpPadState, Int?> {
        val t = s.touches.toMutableList().also { while (it.size < 2) it.add(null) }
        val slot = t.indexOfFirst { it == null }.takeIf { it in 0..1 } ?: return s to null
        val id = next; next = (next + 1) and 0x7f
        t[slot] = RpTouch(id, x, y)
        return s.copy(touches = t) to id
    }
    fun move(s: RpPadState, id: Int, x: Int, y: Int): RpPadState =
        s.copy(touches = s.touches.map { if (it?.id == id) RpTouch(id, x, y) else it })
    fun up(s: RpPadState, id: Int): RpPadState = s.copy(touches = s.touches.map { if (it?.id == id) null else it })
}

/** Bajty stavu a událostí (díl 7, § 2, § 4) – čisté funkce. */
object RpPadCodec {
    private const val S = 0.7071067811865476

    /** LE u16 senzoru (§ 2.2, float32 v daném pořadí; mimo rozsah ořez – O29). */
    fun sensor(v: Float, min: Float, max: Float): Int {
        val c = if (v < min) min else if (v > max) max else v
        val d = c - min
        val p = 65535f * d
        val r = p / (max - min)
        return r.toInt() and 0xFFFF
    }

    /** Zhuštěný kvaternion (§ 2.3). */
    fun packQuat(x: Float, y: Float, z: Float, w: Float): Int {
        val q = floatArrayOf(x, y, z, w)
        var i = 0
        for (k in 1..3) if (kotlin.math.abs(q[k]) > kotlin.math.abs(q[i])) i = k
        var r = (if (q[i] < 0) 1 else 0) or (i shl 1)
        var slot = 0
        for (k in 0..3) {
            if (k == i) continue
            var c = q[k]
            if (c.toDouble() < -S) c = (-S).toFloat() else if (c.toDouble() > S) c = S.toFloat()
            c = (c.toDouble() + S).toFloat()
            c = (c.toDouble() * (511.0 / (2.0 * S))).toFloat()
            val n = c.toInt() and 0x1ff
            r = r or (n shl (3 + 9 * slot))
            slot++
        }
        return r
    }

    fun stateBytes(s: RpPadState): ByteArray {
        val b = ByteArray(28)
        b[0] = 0xa0.toByte()
        fun le16(o: Int, v: Int) { b[o] = v.toByte(); b[o + 1] = (v ushr 8).toByte() }
        fun be16(o: Int, v: Int) { b[o] = (v ushr 8).toByte(); b[o + 1] = v.toByte() }
        le16(1, sensor(s.gyroX, -30f, 30f)); le16(3, sensor(s.gyroY, -30f, 30f)); le16(5, sensor(s.gyroZ, -30f, 30f))
        le16(7, sensor(s.accelX, -5f, 5f)); le16(9, sensor(s.accelY, -5f, 5f)); le16(11, sensor(s.accelZ, -5f, 5f))
        val q = packQuat(s.orientX, s.orientY, s.orientZ, s.orientW)
        for (k in 0 until 4) b[13 + k] = (q ushr (8 * k)).toByte()
        be16(17, s.leftX.coerceIn(-32768, 32767)); be16(19, s.leftY.coerceIn(-32768, 32767))
        be16(21, s.rightX.coerceIn(-32768, 32767)); be16(23, s.rightY.coerceIn(-32768, 32767))
        b[27] = 1
        return b
    }

    private val CODES = intArrayOf(0x88, 0x89, 0x8a, 0x8b, 0x82, 0x83, 0x80, 0x81, 0x84, 0x85)
    private val TWO_DOWN = intArrayOf(0xaf, 0xb0, 0xac, 0xad, 0xb1, 0xae)
    private val TWO_UP = intArrayOf(0x8f, 0x90, 0x8c, 0x8d, 0x91, 0x8e)

    fun buttonEvent(bit: Int, down: Boolean): ByteArray =
        if (bit < 10) byteArrayOf(0x80.toByte(), CODES[bit].toByte(), if (down) 0xff.toByte() else 0)
        else byteArrayOf(0x80.toByte(), (if (down) TWO_DOWN[bit - 10] else TWO_UP[bit - 10]).toByte())

    fun triggerEvent(right: Boolean, value: Int): ByteArray =
        byteArrayOf(0x80.toByte(), (if (right) 0x87 else 0x86).toByte(), value.coerceIn(0, 255).toByte())

    fun touchEvent(down: Boolean, id: Int, x: Int, y: Int): ByteArray {
        // podle vektoru H0 (knihovna): horní bity y se do X2Y1 nemaskují – (5000, 5000) → 38 93 88; pro y ≤ 941 bez rozdílu
        return byteArrayOf((if (down) 0xd0 else 0xc0).toByte(), (id and 0x7f).toByte(), ((x shr 4) and 0xff).toByte(),
            ((((x and 0xf) shl 4) or (y shr 8)) and 0xff).toByte(), (y and 0xff).toByte())
    }

    /** Události z jedné změny (§ 4.2, s O30), v pořadí vzniku (nejstarší první). */
    fun events(prev: RpPadState, now: RpPadState): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        val pb = prev.buttons and 0xFFFF; val nb = now.buttons and 0xFFFF
        for (bit in 0..15) if (pb and (1 shl bit) != 0 && nb and (1 shl bit) == 0) out += buttonEvent(bit, false)
        for (i in 0..1) {
            val p = prev.touches.getOrNull(i); val n = now.touches.getOrNull(i)
            if (p != null && (n == null || n.id != p.id)) {
                out += touchEvent(false, p.id, p.x, p.y)
                if (n != null) out += touchEvent(true, n.id, n.x, n.y)        // O30
            } else if (n != null && (p == null || p.id != n.id || p.x != n.x || p.y != n.y)) out += touchEvent(true, n.id, n.x, n.y)
        }
        for (bit in 0..15) if (pb and (1 shl bit) == 0 && nb and (1 shl bit) != 0) out += buttonEvent(bit, true)
        if (prev.l2 != now.l2) out += triggerEvent(false, now.l2)
        if (prev.r2 != now.r2) out += triggerEvent(true, now.r2)
        return out
    }
}

sealed class RpPadOut {
    class State(val seq: Int, val body: ByteArray) : RpPadOut()
    class History(val seq: Int, val count: Int, val events: ByteArray) : RpPadOut()
}

/**
 * Odesílač ovladače (díl 7, § 5) s časem zvenku: stav při změně páček/senzorů hned, jinak à 200 ms; historie hned,
 * paket za paketem, opakování posledního za 20/50/100/200 ms. Vnitřně synchronizovaný.
 */
class RpPadSender(startMs: Long) {
    private var prev = RpPadState.IDLE          // poslední předaný stav
    private var current = RpPadState.IDLE
    private var lastSent = RpPadState.IDLE      // poslední odeslaný stav (pohyb)
    private var stateSeq = 0
    private var lastStateMs = startMs
    private var stateNow = false
    private var eventNo = 0
    private val memory = ArrayDeque<ByteArray>()   // nejvýš 8 předchozích událostí, nejnovější na konci
    private val queue = ArrayDeque<RpPadOut.History>()
    private var repeat: RpPadOut.History? = null
    private var repeatBase = 0L
    private var repeatIdx = 0

    @Synchronized fun set(state: RpPadState) {
        if (!state.sameAs(prev)) {
            for (e in RpPadCodec.events(prev, state)) {
                val items = listOf(e) + memory.reversed()
                val body = items.fold(ByteArray(0)) { a, b -> a + b }
                queue.addLast(RpPadOut.History(eventNo, items.size, body))
                while (queue.size > 64) queue.removeFirst()
                eventNo = (eventNo + 1) and 0xFFFF
                memory.addLast(e); while (memory.size > 8) memory.removeFirst()
            }
        }
        if (!state.sameMotion(lastSent)) stateNow = true
        prev = state
        current = state
    }

    @Synchronized fun onTime(nowMs: Long): List<RpPadOut> {
        val out = ArrayList<RpPadOut>()
        do {
            if (stateNow || nowMs - lastStateMs >= 200) {
                out += RpPadOut.State(stateSeq, RpPadCodec.stateBytes(current))
                stateSeq = (stateSeq + 1) and 0xFFFF
                lastStateMs = nowMs; lastSent = current; stateNow = false
            }
            val h = queue.removeFirstOrNull()
            if (h != null) { out += h; repeat = h; repeatBase = nowMs; repeatIdx = 0 }
        } while (queue.isNotEmpty())
        val r = repeat
        if (r != null && repeatIdx < REPEATS.size && nowMs - repeatBase >= REPEATS[repeatIdx]) {
            out += r; repeatIdx++
            if (repeatIdx >= REPEATS.size) repeat = null
        }
        return out
    }

    @Synchronized fun nextDeadline(): Long {
        if (stateNow || queue.isNotEmpty()) return Long.MIN_VALUE
        var d = lastStateMs + 200
        val r = repeat
        if (r != null && repeatIdx < REPEATS.size) d = minOf(d, repeatBase + REPEATS[repeatIdx])
        return d
    }

    companion object { val REPEATS = longArrayOf(20, 50, 100, 200) }
}

/** Události ovladače od konzole (díl 7, § 6). */
sealed class RpPadEvent {
    class Rumble(val left: Int, val right: Int, val raw0: Int) : RpPadEvent() { override fun toString() = "Rumble($left, $right)" }
    class TriggerEffects(val leftType: Int, val left: ByteArray, val rightType: Int, val right: ByteArray) : RpPadEvent() {
        override fun toString() = "TriggerEffects(0x%x, 0x%x)".format(leftType, rightType)
    }
    object MotionReset : RpPadEvent() { override fun toString() = "MotionReset" }
    class HapticIntensity(val value: Int) : RpPadEvent() { override fun toString() = "HapticIntensity($value)" }
    class TriggerIntensity(val value: Int) : RpPadEvent() { override fun toString() = "TriggerIntensity($value)" }
    class Led(val r: Int, val g: Int, val b: Int) : RpPadEvent() { override fun toString() = "Led(%02x %02x %02x)".format(r, g, b) }
    class PlayerIndex(val index: Int) : RpPadEvent() { override fun toString() = "PlayerIndex($index)" }
}

/** Rozbor typů dat 7/9/11 (díl 7, § 6.1–6.3); u informací o ovladači vydává jen změny. */
class RpPadInfo {
    private var player = 0; private var r = 0; private var g = 0; private var b = 0
    private var haptic = 1; private var trigger = 1

    fun parse(dataType: Int, data: ByteArray): List<RpPadEvent> {
        fun u(i: Int) = data[i].toInt() and 0xFF
        return when (dataType) {
            7 -> if (data.size < 3) emptyList() else listOf(RpPadEvent.Rumble(u(1), u(2), u(0)))
            11 -> if (data.size < 25) emptyList()
                  else listOf(RpPadEvent.TriggerEffects(u(1), data.copyOfRange(5, 15), u(2), data.copyOfRange(15, 25)))
            9 -> {
                val o = when (data.size) { 25 -> 8; 17 -> 0; else -> return emptyList() }
                val out = ArrayList<RpPadEvent>()
                if (u(o + 4) != 0) out += RpPadEvent.MotionReset
                val hi = u(o + 12); val ti = u(o + 13)
                if (hi != haptic) { haptic = hi; out += RpPadEvent.HapticIntensity(hi) }
                if (ti != trigger) { trigger = ti; out += RpPadEvent.TriggerIntensity(ti) }
                if (u(o + 1) != r || u(o + 2) != g || u(o + 3) != b) { r = u(o + 1); g = u(o + 2); b = u(o + 3); out += RpPadEvent.Led(r, g, b) }
                if (u(o) != player) { player = u(o); out += RpPadEvent.PlayerIndex(player) }
                out
            }
            else -> emptyList()
        }
    }
}

/** Haptika DualSense (díl 7, § 6.4): z dešifrovaného těla vydá rámce, jen sériově novější než poslední předaný. */
class RpHaptics {
    private var last = 0
    private var started = false

    fun unit(header: AvHeader, body: ByteArray): List<ByteArray> {
        if (header.codec != 5 || body.isEmpty()) return emptyList()
        val fec = header.fecWord
        val src = fec and 0xf; val nFec = (fec shr 4) and 0xf; val size = (fec shr 8) and 0xff
        if (src + nFec != header.unitsTotal || body.size != size * header.unitsTotal || size == 0) return emptyList()
        if (header.frameIndex > 32768) started = true
        val out = ArrayList<ByteArray>()
        for (k in 0 until header.unitsTotal) {
            val frame = if (k < src) (header.frameIndex + k) and 0xFFFF else {
                val j = k - src
                if (!started && header.frameIndex + j < nFec + 1) continue
                (header.frameIndex - nFec + j) and 0xFFFF
            }
            if (Serial.gt16(frame, last)) { last = frame; out += body.copyOfRange(k * size, (k + 1) * size) }
        }
        return out
    }
}

/** Volitelný filtr natočení z gyroskopu a akcelerometru (díl 7, § 3) – Madgwickův filtr IMU ve float32. */
class RpMotionTracker {
    private var w = 0f; private var x = 0f; private var y = 0f; private var z = 0f
    private var samples = 0
    private var lastUs = 0L
    private var gx = 0f; private var gy = 0f; private var gz = 0f
    private var ax = 0f; private var ay = 1f; private var az = 0f
    private var rawAx = 0f; private var rawAy = 1f; private var rawAz = 0f
    private var zeroX = 0f; private var zeroY = 0f; private var zeroZ = 0f
    private var pw = 1f; private var px = 0f; private var py = 0f; private var pz = 0f   // vyhlazený výstup
    private var haveOut = false

    init { start() }

    private fun start() {
        w = 0.70710678118654752440f; x = 0.70710678118654752440f; y = 0f; z = 0f
        samples = 0; haveOut = false
    }

    private fun invSqrt(v: Float): Float = (1.0 / kotlin.math.sqrt(v.toDouble())).toFloat()

    fun sample(gx: Float, gy: Float, gz: Float, ax0: Float, ay0: Float, az0: Float, timeUs: Long) {
        rawAx = ax0; rawAy = ay0; rawAz = az0
        val ax = ax0 - zeroX; val ay = ay0 - zeroY; val az = az0 - zeroZ
        this.gx = gx; this.gy = gy; this.gz = gz; this.ax = ax; this.ay = ay; this.az = az
        samples++
        val t = timeUs and 0xFFFFFFFFL
        if (samples == 1) { lastUs = t; smooth(); return }
        val delta = (t - lastUs) and 0xFFFFFFFFL
        lastUs = t
        val dt = delta.toFloat() / 1000000f
        val beta = if (samples < 30) 20f else 0.05f
        var q0 = w; var q1 = x; var q2 = y; var q3 = z
        var qDot1 = 0.5f * (-q1 * gx - q2 * gy - q3 * gz)
        var qDot2 = 0.5f * (q0 * gx + q2 * gz - q3 * gy)
        var qDot3 = 0.5f * (q0 * gy - q1 * gz + q3 * gx)
        var qDot4 = 0.5f * (q0 * gz + q1 * gy - q2 * gx)
        if (!(ax == 0f && ay == 0f && az == 0f)) {
            var rn = invSqrt(ax * ax + ay * ay + az * az)
            val nax = ax * rn; val nay = ay * rn; val naz = az * rn
            val _2q0 = 2f * q0; val _2q1 = 2f * q1; val _2q2 = 2f * q2; val _2q3 = 2f * q3
            val _4q0 = 4f * q0; val _4q1 = 4f * q1; val _4q2 = 4f * q2
            val _8q1 = 8f * q1; val _8q2 = 8f * q2
            val q0q0 = q0 * q0; val q1q1 = q1 * q1; val q2q2 = q2 * q2; val q3q3 = q3 * q3
            var s0 = _4q0 * q2q2 + _2q2 * nax + _4q0 * q1q1 - _2q1 * nay
            var s1 = _4q1 * q3q3 - _2q3 * nax + 4f * q0q0 * q1 - _2q0 * nay - _4q1 + _8q1 * q1q1 + _8q1 * q2q2 + _4q1 * naz
            var s2 = 4f * q0q0 * q2 + _2q0 * nax + _4q2 * q3q3 - _2q3 * nay - _4q2 + _8q2 * q1q1 + _8q2 * q2q2 + _4q2 * naz
            var s3 = 4f * q1q1 * q3 - _2q1 * nax + 4f * q2q2 * q3 - _2q2 * nay
            val ss = s0 * s0 + s1 * s1 + s2 * s2 + s3 * s3
            if (ss > 1e-6f) {
                rn = invSqrt(ss)
                s0 *= rn; s1 *= rn; s2 *= rn; s3 *= rn
                qDot1 -= beta * s0; qDot2 -= beta * s1; qDot3 -= beta * s2; qDot4 -= beta * s3
            }
        }
        q0 += qDot1 * dt; q1 += qDot2 * dt; q2 += qDot3 * dt; q3 += qDot4 * dt
        val rn = invSqrt(q0 * q0 + q1 * q1 + q2 * q2 + q3 * q3)
        w = q0 * rn; x = q1 * rn; y = q2 * rn; z = q3 * rn
        smooth()
    }

    private fun smooth() {
        val f = 0.0007f
        fun s(p: Float, c: Float): Float {
            val d = kotlin.math.abs(c - p)
            return when {
                d < f / 2 -> p
                d < f -> 0.75f * p + 0.25f * c
                d < 2 * f -> 0.6f * p + 0.4f * c
                else -> c
            }
        }
        if (!haveOut) { pw = w; px = x; py = y; pz = z; haveOut = true; return }
        pw = s(pw, w); px = s(px, x); py = s(py, y); pz = s(pz, z)
    }

    /** Reset pohybu od konzole: nula akcelerometru = poslední skutečné zrychlení − (0, 1, 0), filtr znovu. */
    fun reset() {
        zeroX = rawAx; zeroY = rawAy - 1f; zeroZ = rawAz
        val (a, b, c) = Triple(rawAx, rawAy, rawAz)
        val t = lastUs
        start()
        sample(gx, gy, gz, a, b, c, t)
    }

    /** Vnitřní kvaternion (w, x, y, z) – pro zkoušky. */
    fun inner(): FloatArray = floatArrayOf(w, x, y, z)

    fun applyTo(s: RpPadState): RpPadState {
        val c = 0.7071067811865476; val sn = -0.7071067811865475
        val ow = (c * pw - sn * px).toFloat(); val ox = (c * px + sn * pw).toFloat()
        val oy = (c * py - sn * pz).toFloat(); val oz = (c * pz + sn * py).toFloat()
        return s.copy(gyroX = gx, gyroY = gy, gyroZ = gz, accelX = ax, accelY = ay, accelZ = az,
            orientX = ox, orientY = oy, orientZ = oz, orientW = ow)
    }
}
