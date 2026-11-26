package cz.recaption.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Nahrání do Android TV z iPhonu – most ke core/AtvInstall (AtvTv.kt) a náhrady BigInteger / ByteBuffer. */
class AtvTvTest {
    /** Klíč RSA 2048 vyrobený Javou a adbkey.pub spočtený skutečným java.math.BigInteger (jako AtvInstallTest na Androidu). */
    private val modul = "93445b9782f6e0aad4061f490f17c155519734516b07d1cb339dbeab7c7a249a8c3b98a19b94f06a12d3fc4db183e25ac68995592813a6c04a255ff1a3e52dad9821cd05b36a9428081b64d5a9b9d81ec08ce5be0d6cc04ce2818375e2b9a3b9550e4ce7c7d31c4f498d015d7eedd9a8a8c6953d36acf0fc05589a29cafb0c8c5ae78b5c89c5d892fb50b3512378c4a51813dcf370d191a6c3fd636ac5bbf0e1e744b4d24959305ad0e2415dd8f1214057287ecfb5022d1b2c7e6242f2864db47a3397549c936f5c0b83095d5c9f0a909312a2c33f85c9e6f6c18a8ce38503d5a9127f9b046d4ba7434f46e4eb5b9a4653144fd56f1f9ca33685ba3f94071cc7"
    private val klic = "QAAAAAkbkUnHHAeUP7qFNqOcH2/VTxRTRppb6+RGT0OnS20Em38SqdUDheOMisH25smFP8OiEpOQCp9cXQmDC1xvk5xUlzN6tE2G8kJifiwbLQK1z34oV0Ah8dhdQeLQWjBZSdK0ROfh8LvFamP9w6aR0XDz3BMYpcR4I1GzUPuS2MWJXIvnWowM+8opmlgF/PCsNj2Vxqio2e1+XQGNSU8c08fnTA5VuaO54nWDgeJMwGwNvuWMwB7YuanVZBsIKJRqswXNIZitLeWj8V8lSsCmEyhZlYnGWuKDsU380xJq8JSboZg7jJokenyrvp0zy9EHa1E0l1FVwRcPSR8G1Krg9oKXW0ST4l6naRyxbuGxCd/syhGIoxfbbr4c4uU2DXu8cOgTwC2oGmuIM3mo7fK+SDVk7P/nrry/cN0nZtYQBaVw2j8C0ZOHOzmdJHfbhHPf+xdOSWOi8ZY5JL5DhdpW2kUSjrGeLVuUT+z+gBqc7U/gltJKDcXOL8K+q/2N/A7vaWLzxuGF9bW4M5+9CuYVL1sLYjfIsT7eVT5OYod3QyAQs9OkURZeyJ5hTsl1iLaa2Bv8u4aGKjbgjR+JJRqENDqpGgWPBy1CbSspxYbHa8W1PP953nrkQ7UTqNAX7fHgldYa/UwxN193njGW7bMCE2O4k78dr86XWnOu9lJ4qMmA5ZvwewEAAQA="

    @Test fun verejnyKlicJakoNaAndroidu() {
        assertEquals("$klic ReCaption", AtvTv.verejnyKlic(modul, 65537, "ReCaption"))
        // jiná délka klíče = nic (adbd bere jen 2048 bitů)
        assertEquals("", AtvTv.verejnyKlic("10001", 3, "x"))
    }

    @Test fun adresa() {
        assertEquals("192.168.1.40:5555", AtvTv.adresa(" 192,168,1,40 ").hodnota)
        assertEquals("192.168.1.40:5556", AtvTv.adresa("192.168.1.40:5556").hodnota)
        assertEquals("address", AtvTv.adresa("8.8.8.8").chyba)
        assertFalse(AtvTv.adresa("192.168.1.255").ok)
    }

    private fun dumpsys(kod: Int, vararg prava: String): String =
        "Packages:\n" +
            "  Package [cz.recaption] (4f2a):\n" +
            "    userId=10123\n" +
            "    versionCode=$kod minSdk=26 targetSdk=34\n" +
            "    versionName=1.3.$kod\n" +
            "    requested permissions:\n" +
            prava.joinToString("") { "      $it\n" } +
            "    install permissions:\n" +
            "      android.permission.INTERNET: granted=true\n"

    @Test fun rozhodnutiNikdyNesnizuje() {
        val box = dumpsys(330, "android.permission.INTERNET", "android.permission.SYSTEM_ALERT_WINDOW")
        assertEquals("INSTALL", AtvTv.rozhodnout("Packages:\n", 330).akce)
        assertEquals("UPDATE", AtvTv.rozhodnout(box, 331).akce)
        assertEquals("LAUNCH", AtvTv.rozhodnout(box, 330).akce)
        assertEquals("LAUNCH_NEWER", AtvTv.rozhodnout(box, 329).akce)
        assertEquals("1.3.330", AtvTv.rozhodnout(box, 329).verzeTv)
        // v TV varianta pro telefon (bez kreslení přes jiné appky) – i stejná verze se nahradí
        assertEquals("UPDATE", AtvTv.rozhodnout(dumpsys(330, "android.permission.CAMERA"), 330).akce)
        assertTrue(AtvTv.variantaTelefon(dumpsys(330, "android.permission.CAMERA")))
        assertFalse(AtvTv.variantaTelefon(box))
        // verze nejde přečíst = nic se nepřepisuje
        assertEquals("unknown_version", AtvTv.rozhodnout("  Package [cz.recaption] (1):\n    userId=1\n", 330).chyba)
    }

    @Test fun instalaceASpusteni() {
        assertTrue(AtvTv.chybaInstalace("Performing Streamed Install\nSuccess\n").ok)
        assertEquals("signature", AtvTv.chybaInstalace("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: x]").chyba)
        assertEquals("INSTALL_FAILED_INSUFFICIENT_STORAGE", AtvTv.chybaInstalace("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]").podrobnost)
        assertEquals("install", AtvTv.chybaInstalace("").chyba)
        assertTrue(AtvTv.spusteno("Starting: Intent { cmp=cz.recaption/.MainActivity }"))
        assertFalse(AtvTv.spusteno("Error: Activity class does not exist."))
    }

    @Test fun souboryAVydani() {
        assertEquals(listOf("ReCaption-box-arm64.apk", "ReCaption-box.apk"), AtvTv.soubory("arm64-v8a,armeabi-v7a,armeabi", 330))
        assertEquals(listOf("ReCaption-box-arm32.apk", "ReCaption-box.apk"), AtvTv.soubory("armeabi-v7a,armeabi", 330))
        assertEquals(listOf("ReCaption.apk"), AtvTv.soubory("arm64-v8a", 318))
        assertEquals("https://recaption.pages.dev/d/latest/ReCaption-box.apk", AtvTv.adresaSouboru("latest", "ReCaption-box.apk"))
        assertEquals("https://recaption.pages.dev/d/zkusebni/version.txt", AtvTv.adresaSouboru("zkusebni", "version.txt"))
        val v = AtvTv.vydani("318 1.3.1", "356 1.4-rc11", zkusebni = true)
        assertEquals("zkusebni", v?.kanal)
        assertEquals(356L, v?.kod)
        assertEquals("1.4-rc11", v?.nazev)
        assertEquals("latest", AtvTv.vydani("318 1.3.1", "356 1.4-rc11", zkusebni = false)?.kanal)
        assertEquals("latest", AtvTv.vydani("360 1.4", "356 1.4-rc11", zkusebni = true)?.kanal)
        assertEquals(null, AtvTv.vydani(null, null, zkusebni = true))
    }

    @Test fun krokyPomocnika() {
        assertEquals("find_tv", AtvTv.krok(false, false, false))
        assertEquals("debug", AtvTv.krok(true, false, false))
        assertEquals("confirm", AtvTv.krok(true, true, false))
        assertEquals("ready", AtvTv.krok(true, true, true))
        assertEquals(listOf("package", "connect", "confirm", "check", "download", "install", "verify", "launch"), AtvTv.kroky())
        assertEquals("Sony BRAVIA 4K", AtvTv.model("Sony\n", "BRAVIA 4K\r\n"))
        assertEquals("Google Chromecast", AtvTv.model("Google", "Chromecast"))
        // model už začíná výrobcem – výrobce se neopakuje
        assertEquals("nvidia SHIELD", AtvTv.model("NVIDIA", "nvidia SHIELD"))
        assertEquals("", AtvTv.model("", "<>"))
    }
}
