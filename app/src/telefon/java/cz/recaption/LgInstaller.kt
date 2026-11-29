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
import cz.recaption.core.LgBundle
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
import java.util.TimerTask
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Nahrání ReCaptionu do TV LG ve vývojářském režimu: klíč SSH z Key Serveru TV (odemčený Passphrase)
 * nebo z uloženého spárování, SSH do TV, zjištění verze, nahrání a instalace balíčku, spuštění.
 * Starší verze se přes novější nikdy nedává. Jedna instance = jedno [run], volá se mimo hlavní vlákno.
 */
class LgInstaller(context: Context) {
    class Result(val action: LgAction, val version: String, val launched: Boolean)

    private val app = context.applicationContext
    private val vault = LgVault(app)
    private val jsch = JSch()

    @Volatile private var cancelled = false
    @Volatile private var late = false
    @Volatile private var socket: Socket? = null
    @Volatile private var session: Session? = null
    private var started = 0L
    private var phase = LgPhase.PACKAGE

    fun cancel() {
        cancelled = true
        closeLater()
    }

    fun run(ipText: String, passphrase: String, repair: Boolean, progress: (LgPhase) -> Unit): Result {
        val ip = LgInstall.address(ipText)
        val candidates = LgInstall.passphrase(passphrase)
        if (repair && candidates.isEmpty()) throw LgException(LgError.PASSPHRASE)

        started = System.currentTimeMillis()
        val timer = Timer("tp-lg-limit", true)
        timer.schedule(object : TimerTask() {
            override fun run() {
                late = true
                closeNow()
            }
        }, LgInstall.TIMEOUT_MS)
        var key: ByteArray? = null
        try {
            step(LgPhase.PACKAGE, progress)
            val (manifest, data) = TvPackages.load(app, TvType.LG)
            val bundle = LgInstall.bundle(manifest, data)

            step(LgPhase.KEY, progress)
            key = if (candidates.isEmpty()) {
                if (!vault.paired(ip)) throw LgException(LgError.NOT_PAIRED)
                vault.sshKey(ip) ?: throw LgException(LgError.NOT_PAIRED)
            } else {
                val encrypted = fetchKey(ip)
                try { unlock(encrypted, candidates) } finally { encrypted.fill(0) }
            }
            jsch.addIdentity(LgWire.IDENTITY, key, null, null)

            step(LgPhase.CONNECT, progress)
            val s = connect(ip, if (repair) null else vault.hostKey(ip), key)
            readSessionToken(s, ip)

            step(LgPhase.CHECK, progress)
            val installed = sftp(s).let { ch ->
                try { readVersion(ch) } finally { ch.disconnect() }
            }
            val action = LgInstall.decide(installed, bundle.version)
            if (installed != null) vault.setTvVersion(ip, installed)
            if (action == LgAction.LAUNCH || action == LgAction.LAUNCH_NEWER) {
                step(LgPhase.LAUNCH, progress)
                return Result(action, installed!!, launch(s))
            }

            install(s, bundle, progress)
            vault.setTvVersion(ip, bundle.version)
            step(LgPhase.LAUNCH, progress)
            return Result(action, bundle.version, launch(s))
        } catch (e: Exception) {
            throw LgWire.failure(cancelled, e, phase, late || overdue())
        } finally {
            timer.cancel()
            key?.fill(0)
            try { jsch.removeAllIdentity() } catch (_: Exception) {}
            closeNow()
        }
    }

    // ---------- kontrolní body ----------

    private fun overdue() = System.currentTimeMillis() - started >= LgInstall.TIMEOUT_MS

    private fun checkpoint() {
        if (cancelled) throw LgException(LgError.CANCELLED)
        if (late || overdue()) throw LgException(LgError.TIMEOUT)
    }

    private fun step(p: LgPhase, progress: (LgPhase) -> Unit) {
        checkpoint()
        phase = p
        progress(p)
    }

    private fun closeNow() {
        val sock = socket
        val sess = session
        socket = null
        session = null
        try { sock?.close() } catch (_: Exception) {}
        try { sess?.disconnect() } catch (_: Exception) {}
    }

    private fun closeLater() {
        val sock = socket
        val sess = session
        thread(isDaemon = true, name = "tp-lg-cancel") {
            try { sock?.close() } catch (_: Exception) {}
            try { sess?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun readCapped(input: InputStream, max: Int, code: LgError): ByteArray =
        LgWire.readCapped(input, max, ::checkpoint) { LgException(code) }

    // ---------- klíč ----------

    private fun fetchKey(ip: String): ByteArray {
        val sock = Socket()
        socket = sock
        try {
            sock.connect(InetSocketAddress(ip, LgInstall.KEY_PORT), 6000)
            sock.soTimeout = 6000
            checkpoint()
            sock.getOutputStream().apply { write(LgWire.keyRequest(ip)); flush() }
            val response = readCapped(sock.getInputStream(), LgWire.KEY_MAX, LgError.KEY_SERVER)
            try { return LgInstall.keyFromHttp(response) } finally { response.fill(0) }
        } finally {
            try { sock.close() } catch (_: Exception) {}
            socket = null
        }
    }

    private fun unlock(encrypted: ByteArray, candidates: List<String>): ByteArray {
        val kp = KeyPair.load(jsch, encrypted, null)
        try {
            if (!kp.isEncrypted) throw LgException(LgError.KEY_SERVER)
            for (c in candidates) {
                val pass = c.toByteArray(Charsets.UTF_8)
                val ok = try { kp.decrypt(pass) } finally { pass.fill(0) }
                if (ok) {
                    val out = ByteArrayOutputStream()
                    kp.writePrivateKey(out)
                    return out.toByteArray()
                }
            }
            throw LgException(LgError.PASSPHRASE)
        } finally {
            kp.dispose()
        }
    }

    // ---------- SSH ----------

    /** Kontrola klíče TV: uložený otisk musí sedět, nový se zapamatuje. */
    private class HostCheck(private val saved: String?) : HostKeyRepository {
        @Volatile var seen: String? = null
        @Volatile var changed = false

        override fun check(host: String?, key: ByteArray?): Int {
            val fp = LgWire.fingerprint(key ?: ByteArray(0))
            seen = fp
            return if (LgInstall.hostKeyOk(saved, fp)) HostKeyRepository.OK else {
                changed = true
                HostKeyRepository.CHANGED
            }
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) {}
        override fun remove(host: String?, type: String?) {}
        override fun remove(host: String?, type: String?, key: ByteArray?) {}
        override fun getKnownHostsRepositoryID(): String = LgWire.HOST_STORE_ID
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    private fun connect(ip: String, savedHost: String?, key: ByteArray): Session {
        val check = HostCheck(savedHost)
        jsch.setHostKeyRepository(check)
        val s = jsch.getSession(LgInstall.SSH_USER, ip, LgInstall.SSH_PORT)
        session = s
        s.setConfig("server_host_key", JSch.getConfig("server_host_key") + ",ssh-rsa")
        s.setConfig("PubkeyAcceptedAlgorithms", JSch.getConfig("PubkeyAcceptedAlgorithms") + ",ssh-rsa")
        s.setConfig("PreferredAuthentications", "publickey")
        s.setConfig("StrictHostKeyChecking", "yes")
        s.timeout = 10_000
        try {
            s.connect(10_000)
        } catch (e: Exception) {
            if (check.changed) throw LgException(LgError.HOST_CHANGED)
            throw e
        }
        val fp = check.seen ?: throw LgException(LgError.SSH)
        vault.savePairing(ip, fp, key)
        vault.lastIp = ip
        return s
    }

    private fun sftp(s: Session): ChannelSftp {
        val ch = s.openChannel("sftp") as ChannelSftp
        ch.connect(10_000)
        return ch
    }

    /** Klíč relace vývojářského režimu (pro dny režimu); chyba nevadí. */
    private fun readSessionToken(s: Session, ip: String) {
        try {
            val ch = sftp(s)
            try {
                val bytes = ch.get(LgInstall.SESSION_PATH).use { readCapped(it, LgWire.SESSION_MAX, LgError.VERIFY) }
                LgInstall.sessionToken(String(bytes, Charsets.US_ASCII))?.let { vault.saveToken(ip, it) }
            } finally {
                ch.disconnect()
            }
        } catch (_: Exception) {
        }
    }

    /** Verze ReCaptionu v TV, null = v TV není. */
    private fun readVersion(ch: ChannelSftp): String? {
        val bytes = try {
            ch.get(LgInstall.APPINFO_PATH).use { readCapped(it, LgWire.APPINFO_MAX, LgError.VERIFY) }
        } catch (e: SftpException) {
            if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return null
            throw e
        }
        return LgInstall.installedVersion(String(bytes, Charsets.UTF_8))
    }

    private fun install(s: Session, bundle: LgBundle, progress: (LgPhase) -> Unit) {
        val ch = sftp(s)
        val path = LgWire.tempPath(UUID.randomUUID().toString())
        var requested = false
        var confirmed = false
        try {
            step(LgPhase.UPLOAD, progress)
            try { ch.mkdir(LgInstall.TEMP_DIR) } catch (_: Exception) {}
            ch.put(ByteArrayInputStream(bundle.data), path)
            checkpoint()
            val back = ch.get(path).use { readCapped(it, bundle.data.size + 1, LgError.TRANSFER) }
            if (!back.contentEquals(bundle.data)) throw LgException(LgError.TRANSFER)

            step(LgPhase.INSTALL, progress)
            requested = true
            luna(s, LgWire.INSTALL_URI, LgWire.installPayload(path), subscribe = true) {
                LgInstall.installEvent(it) == true
            }
            confirmed = true

            step(LgPhase.VERIFY, progress)
            if (readVersion(ch) != bundle.version) throw LgException(LgError.VERIFY)
        } finally {
            if (LgWire.removeTemp(requested, confirmed)) {
                try { ch.rm(path) } catch (_: Exception) {}
            }
            ch.disconnect()
        }
    }

    /** Spustí ReCaption v TV; nepovedené spuštění není chyba nahrání. */
    private fun launch(s: Session): Boolean = try {
        var answer = false
        luna(s, LgWire.LAUNCH_URI, LgWire.launchPayload(), subscribe = false) { line ->
            val a = LgWire.launchAnswer(line)
            if (a != null) answer = a
            a != null
        }
        answer
    } catch (_: Exception) {
        false
    }

    /** Zavolá službu TV přes luna-send-pub a čte výstup, dokud [judge] neřekne hotovo. */
    private fun luna(s: Session, uri: String, json: String, subscribe: Boolean, judge: (String) -> Boolean) {
        val ch = s.openChannel("exec") as ChannelExec
        ch.setCommand(LgWire.luna(uri, json, subscribe))
        val input = ch.inputStream
        val stdin = ch.outputStream
        try {
            ch.connect(10_000)
            val lines = LgWire.Lines(judge)
            while (true) {
                checkpoint()
                if (input.available() > 0) {
                    val b = input.read()
                    if (b < 0) throw LgException(LgError.INSTALL)
                    if (lines.feed(b.toChar())) return
                } else if (ch.isClosed) {
                    if (input.available() > 0) continue
                    lines.finish()
                    return
                } else {
                    Thread.sleep(40)
                }
            }
        } finally {
            try { stdin.close() } catch (_: Exception) {}
            ch.disconnect()
        }
    }
}
