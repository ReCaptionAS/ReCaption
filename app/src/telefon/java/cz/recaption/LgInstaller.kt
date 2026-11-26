package cz.recaption

import android.content.Context
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.UserInfo
import cz.recaption.core.LgAction
import cz.recaption.core.LgError
import cz.recaption.core.LgException
import cz.recaption.core.LgInstall
import cz.recaption.core.LgPhase
import cz.recaption.core.LgWire
import cz.recaption.core.TvType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Timer
import java.util.UUID
import kotlin.concurrent.schedule

/**
 * Nahrání ReCaptionu do TV LG ve vývojářském režimu (jen varianta „telefon“):
 * klíč SSH z Key Serveru TV (odemčený Passphrase) nebo z uloženého spárování → SSH do TV →
 * verze v TV → nahrát balíček a nainstalovat (jen když je v TV starší nebo žádná – nikdy nesnižovat) → spustit.
 * Jedno [run] na instanci, blokující, mimo hlavní vlákno; [cancel] z UI vlákna.
 */
class LgInstaller(context: Context) {
    class Result(val action: LgAction, val version: String, val launched: Boolean)

    private val app = context.applicationContext
    private val vault = LgVault(app)
    private val jsch = JSch()

    @Volatile private var cancelled = false
    @Volatile private var socket: Socket? = null
    @Volatile private var session: Session? = null
    private var phase = LgPhase.PACKAGE
    private var started = 0L
    private var key: ByteArray? = null

    fun cancel() {
        cancelled = true
        Thread({ closeAll() }, "tp-lg-zrusit").apply { isDaemon = true }.start()
    }

    fun run(ipText: String, passphrase: String, repair: Boolean, progress: (LgPhase) -> Unit): Result {
        val ip = LgInstall.address(ipText)
        val candidates = LgInstall.passphrase(passphrase)
        if (repair && candidates.isEmpty()) throw LgException(LgError.PASSPHRASE)
        started = System.currentTimeMillis()
        val timer = Timer("tp-lg-limit", true)
        timer.schedule(LgInstall.TIMEOUT_MS) { closeAll() }
        try {
            return install(ip, candidates, repair, progress)
        } catch (e: Exception) {
            throw LgWire.failure(cancelled, e, phase, late())
        } finally {
            timer.cancel()
            key?.fill(0); key = null
            runCatching { jsch.removeAllIdentity() }
            closeAll()
        }
    }

    // ---- postup ----

    private fun install(ip: String, candidates: List<String>, repair: Boolean, progress: (LgPhase) -> Unit): Result {
        fun step(p: LgPhase) { checkpoint(); phase = p; progress(p) }

        step(LgPhase.PACKAGE)
        val (manifest, data) = TvPackages.load(app, TvType.LG)
        val bundle = LgInstall.bundle(manifest, data)

        step(LgPhase.KEY)
        val k = if (candidates.isEmpty()) {
            if (!vault.paired(ip)) throw LgException(LgError.NOT_PAIRED)
            vault.sshKey(ip) ?: throw LgException(LgError.NOT_PAIRED)
        } else {
            val locked = fetchKey(ip)
            try { unlock(locked, candidates) } finally { locked.fill(0) }
        }
        key = k
        jsch.addIdentity(LgWire.IDENTITY, k, null, null)

        step(LgPhase.CONNECT)
        val s = connect(ip, if (repair) null else vault.hostKey(ip), k)
        readSessionToken(s, ip)

        step(LgPhase.CHECK)
        val installed = sftp(s) { readVersion(it) }
        val action = LgInstall.decide(installed, bundle.version)
        if (installed != null) vault.setTvVersion(ip, installed)
        if (action == LgAction.LAUNCH || action == LgAction.LAUNCH_NEWER) {
            // v TV je stejná nebo novější verze: nic nenahrávat, jen spustit
            step(LgPhase.LAUNCH)
            return Result(action, installed!!, launch(s))
        }

        upload(s, bundle.data, bundle.version, ::step)
        vault.setTvVersion(ip, bundle.version)
        step(LgPhase.LAUNCH)
        return Result(action, bundle.version, launch(s))
    }

    private fun checkpoint() {
        if (cancelled) throw LgException(LgError.CANCELLED)
        if (late()) throw LgException(LgError.TIMEOUT)
    }

    private fun late() = started > 0 && System.currentTimeMillis() - started >= LgInstall.TIMEOUT_MS

    private fun closeAll() {
        socket?.let { runCatching { it.close() } }
        session?.let { runCatching { it.disconnect() } }
        socket = null
        session = null
    }

    private fun readCapped(input: InputStream, max: Int, code: LgError): ByteArray =
        LgWire.readCapped(input, max, ::checkpoint) { LgException(code) }

    // ---- klíč SSH ----

    /** Zašifrovaný klíč z Key Serveru TV (holý soket – HTTP bez šifrování aplikace jinak nesmí). */
    private fun fetchKey(ip: String): ByteArray {
        val sock = Socket()
        socket = sock
        try {
            sock.connect(InetSocketAddress(ip, LgInstall.KEY_PORT), 6000)
            sock.soTimeout = 6000
            checkpoint()
            sock.getOutputStream().apply { write(LgWire.keyRequest(ip)); flush() }
            val answer = readCapped(sock.getInputStream(), LgWire.KEY_MAX, LgError.KEY_SERVER)
            try { return LgInstall.keyFromHttp(answer) } finally { answer.fill(0) }
        } finally {
            runCatching { sock.close() }
            socket = null
        }
    }

    /** Odemknout klíč Passphrase; výsledek = nešifrovaný PEM, jak ho zapíše knihovna SSH. */
    private fun unlock(locked: ByteArray, candidates: List<String>): ByteArray {
        val pair = KeyPair.load(jsch, locked, null)
        try {
            if (!pair.isEncrypted) throw LgException(LgError.KEY_SERVER)
            val ok = candidates.any { c ->
                val pass = c.toByteArray(Charsets.UTF_8)
                try { pair.decrypt(pass) } finally { pass.fill(0) }
            }
            if (!ok) throw LgException(LgError.PASSPHRASE)
            val out = ByteArrayOutputStream()
            pair.writePrivateKey(out)
            return out.toByteArray()
        } finally {
            pair.dispose()
        }
    }

    // ---- SSH ----

    /** Známý klíč TV: jen jeden otisk, uložený u spárování; nic se nezapisuje do souboru. */
    private class TvKeys(private val saved: String?) : HostKeyRepository {
        @Volatile var seen: String? = null
        @Volatile var changed = false

        override fun check(host: String?, key: ByteArray): Int {
            val f = LgWire.fingerprint(key)
            seen = f
            if (LgInstall.hostKeyOk(saved, f)) return HostKeyRepository.OK
            changed = true
            return HostKeyRepository.CHANGED
        }
        override fun add(hostkey: HostKey?, ui: UserInfo?) {}
        override fun remove(host: String?, type: String?) {}
        override fun remove(host: String?, type: String?, key: ByteArray?) {}
        override fun getKnownHostsRepositoryID() = LgWire.HOST_STORE_ID
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    private fun connect(ip: String, saved: String?, k: ByteArray): Session {
        val known = TvKeys(saved)
        jsch.hostKeyRepository = known
        val s = jsch.getSession(LgInstall.SSH_USER, ip, LgInstall.SSH_PORT)
        session = s
        // starší TV umí jen podpis ssh-rsa – povolit jen pro toto spojení
        s.setConfig("server_host_key", JSch.getConfig("server_host_key") + ",ssh-rsa")
        s.setConfig("PubkeyAcceptedAlgorithms", JSch.getConfig("PubkeyAcceptedAlgorithms") + ",ssh-rsa")
        s.setConfig("PreferredAuthentications", "publickey")
        s.setConfig("StrictHostKeyChecking", "yes")
        s.timeout = 10_000
        try {
            s.connect(10_000)
        } catch (e: Exception) {
            if (known.changed) throw LgException(LgError.HOST_CHANGED)
            throw e
        }
        val host = known.seen ?: throw LgException(LgError.SSH)
        // první spojení věří domácí síti; otisk se mění jen po úspěšném spojení
        vault.savePairing(ip, host, k)
        vault.lastIp = ip
        return s
    }

    /** Klíč relace vývojářského režimu (pro zbývající dny); nepovede se = nevadí. */
    private fun readSessionToken(s: Session, ip: String) {
        try {
            val text = sftp(s) { ch ->
                String(ch.get(LgInstall.SESSION_PATH).use { readCapped(it, LgWire.SESSION_MAX, LgError.VERIFY) }, Charsets.US_ASCII)
            }
            LgInstall.sessionToken(text)?.let { vault.saveToken(ip, it) }
        } catch (_: Exception) {}
    }

    private fun <T> sftp(s: Session, work: (ChannelSftp) -> T): T {
        val ch = s.openChannel("sftp") as ChannelSftp
        try {
            ch.connect(10_000)
            return work(ch)
        } finally {
            ch.disconnect()
        }
    }

    /** Verze ReCaptionu v TV; null = v TV není. */
    private fun readVersion(ch: ChannelSftp): String? {
        val text = try {
            String(ch.get(LgInstall.APPINFO_PATH).use { readCapped(it, LgWire.APPINFO_MAX, LgError.VERIFY) }, Charsets.UTF_8)
        } catch (e: SftpException) {
            if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return null
            throw e
        }
        return LgInstall.installedVersion(text)
    }

    // ---- nahrání a instalace ----

    private fun upload(s: Session, data: ByteArray, version: String, step: (LgPhase) -> Unit) {
        val ch = s.openChannel("sftp") as ChannelSftp
        val path = LgWire.tempPath(UUID.randomUUID().toString())
        var requested = false
        var confirmed = false
        try {
            step(LgPhase.UPLOAD)
            ch.connect(10_000)
            runCatching { ch.mkdir(LgInstall.TEMP_DIR) }   // nejspíš už je
            ch.put(ByteArrayInputStream(data), path)
            checkpoint()
            val back = ch.get(path).use { readCapped(it, data.size + 1, LgError.TRANSFER) }
            if (!back.contentEquals(data)) throw LgException(LgError.TRANSFER)

            step(LgPhase.INSTALL)
            requested = true
            luna(s, LgWire.INSTALL_URI, LgWire.installPayload(path), subscribe = true) { line ->
                LgInstall.installEvent(line) == true
            }
            confirmed = true

            step(LgPhase.VERIFY)
            // verze přes vlastní krátký kanál (jako CHECK); kanál nahrávání se zavře až potom
            if (sftp(s) { readVersion(it) } != version) throw LgException(LgError.VERIFY)
        } finally {
            // TV mohla instalaci dostat a ještě balíček číst – pak ho nechat
            if (LgWire.removeTemp(requested, confirmed)) runCatching { ch.rm(path) }
            ch.disconnect()
        }
    }

    /** Spustit ReCaption v TV; nepovedené spuštění není chyba nahrání. */
    private fun launch(s: Session): Boolean {
        var launched = false
        return try {
            luna(s, LgWire.LAUNCH_URI, LgWire.launchPayload(), subscribe = false) { line ->
                val answer = LgWire.launchAnswer(line)
                if (answer != null) launched = answer
                answer != null
            }
            launched
        } catch (_: Exception) {
            false
        }
    }

    /** Zavolá službu TV přes luna-send-pub a čte řádky, dokud [judge] neřekne hotovo. */
    private fun luna(s: Session, uri: String, json: String, subscribe: Boolean, judge: (String) -> Boolean) {
        val ch = s.openChannel("exec") as ChannelExec
        ch.setCommand(LgWire.luna(uri, json, subscribe))
        val input = ch.inputStream
        val stdin = ch.outputStream   // zůstává otevřený: -i drží odběr, dokud je vstup otevřený
        try {
            ch.connect(10_000)
            val lines = LgWire.Lines(judge)
            while (true) {
                checkpoint()
                when {
                    input.available() > 0 -> {
                        val b = input.read()
                        if (b < 0) throw LgException(LgError.INSTALL)
                        if (lines.feed(b.toChar())) return
                    }
                    ch.isClosed -> {
                        if (input.available() > 0) continue
                        lines.finish()
                        return
                    }
                    else -> Thread.sleep(40)
                }
            }
        } finally {
            runCatching { stdin.close() }
            ch.disconnect()
        }
    }
}
