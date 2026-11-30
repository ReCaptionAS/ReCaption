package cz.recaption

import android.content.Context
import com.google.android.gms.tasks.Task
import cz.recaption.core.NativeTrace
import java.io.File
import java.io.RandomAccessFile
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Zápis stopy [NativeTrace] („co právě běží v nativní části“) do souboru `nativni-stopa.bin` namapovaného do paměti –
 * zápis je jen zápis do paměti (žádné volání systému na každý snímek) a obsah přežije i pád procesu. Při spuštění
 * aplikace ([init]) se stopa minulého procesu přečte ([previous]) pro hlášení pádu ([ExitReasons]) a začne nová.
 * Jen diagnostika: když cokoli selže, appka jede dál bez stopy.
 */
object NativeStopa {
    private const val FILE = "nativni-stopa.bin"
    @Volatile private var buf: MappedByteBuffer? = null
    private val running = IntArray(NativeTrace.Part.entries.size)
    private val done = IntArray(NativeTrace.Part.entries.size)

    @PublishedApi internal val DIRECT = java.util.concurrent.Executor { it.run() }

    /** Stopa minulého procesu (přečtená při [init]), nebo null. */
    @Volatile var previous: NativeTrace.Snapshot? = null
        private set

    /** Při spuštění aplikace (před [ExitReasons.check]): přečíst stopu minulého procesu a začít novou. */
    fun init(c: Context) {
        try {
            val f = File(c.filesDir, FILE)
            previous = if (f.exists()) NativeTrace.read(f.readBytes()) else null
            RandomAccessFile(f, "rw").use { raf ->
                raf.setLength(NativeTrace.SIZE.toLong())
                val m = raf.channel.map(FileChannel.MapMode.READ_WRITE, 0, NativeTrace.SIZE.toLong())
                NativeTrace.reset(m, android.os.Process.myPid())
                buf = m
            }
        } catch (_: Throwable) { buf = null }
    }

    fun begin(p: NativeTrace.Part, label: String) {
        val b = buf ?: return
        synchronized(this) {
            try { NativeTrace.begin(b, p, System.currentTimeMillis(), ++running[p.ordinal], label) } catch (_: Throwable) {}
        }
    }

    fun end(p: NativeTrace.Part) {
        val b = buf ?: return
        synchronized(this) {
            val i = p.ordinal
            running[i] = (running[i] - 1).coerceAtLeast(0); done[i]++
            try { NativeTrace.end(b, p, running[i], done[i]) } catch (_: Throwable) {}
        }
    }

    /** Úloha knihovny (ML Kit) se stopou: začátek hned, konec až úloha opravdu doběhne (i po vypršení čekání). */
    inline fun <T> task(p: NativeTrace.Part, label: String, start: () -> Task<T>): Task<T> {
        begin(p, label)
        val t = try { start() } catch (e: Throwable) { end(p); throw e }
        // přímo na vlákně knihovny – hlavní vlákno může být zrovna zaneprázdněné a stopa by lhala
        t.addOnCompleteListener(DIRECT) { end(p) }
        return t
    }

    /** Synchronní práce se stopou. */
    inline fun <T> run(p: NativeTrace.Part, label: String, block: () -> T): T {
        begin(p, label)
        try { return block() } finally { end(p) }
    }
}
