// Společná logika ReCaptionu (app/src/main/java/cz/recaption/core) přeložená pro iPhone (Kotlin/Native).
// Soubory z Androidu se berou beze změny; co v nich je jen pro Javu, nahrazují soubory v src/nahrady.
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins { kotlin("multiplatform") version "2.0.21" }

val jadro = rootDir.resolve("../../app/src/main/java/cz/recaption/core").normalize()
val prepis = rootDir.resolve("src/prepis")
// Testy logiky z Androidu jsou od 26. 11. 2026 v soukromém repu ReCaption-data (testy/src/test/kotlin/cz/recaption/core):
// cesta v proměnné RECAPTION_TESTY (ios.yml ji nastaví po stažení), jinak ReCaption-data vedle tohoto repa. Bez nich
// běží jen testy v src/testy.
val testy: File? = (System.getenv("RECAPTION_TESTY")?.let { file(it) }
    ?: rootDir.resolve("../../../Recaption-data/testy/src/test/kotlin/cz/recaption/core")).takeIf { it.isDirectory }

kotlin {
    // Linux jen pro překlad a testy bez Macu (cloudové sezení); pro iPhone framework Jadro (statický) do Xcode
    linuxX64()
    // jen místně na PC s Windows (-Pwindows): testy jádra pro iPhone se dají pustit bez Macu (mingwX64Test)
    if (providers.gradleProperty("windows").isPresent) mingwX64()
    macosArm64() // testy z Androidu na Macu (GitHub)
    val xcf = XCFramework("Jadro")
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Jadro"
            isStatic = true
            xcf.add(this)
        }
    }
    sourceSets {
        all { languageSettings.optIn("kotlin.ExperimentalStdlibApi"); languageSettings.optIn("kotlin.io.encoding.ExperimentalEncodingApi"); languageSettings.optIn("kotlin.experimental.ExperimentalNativeApi") }
        val commonMain by getting {
            kotlin.srcDir(jadro)
            // Kopie souborů core jen pro iPhone (od 1. 12. 2026): přepis LG/Xbox/čtení a vlastní spojení s PS5 (core/rp) z pokusné
            // větve iPhonu, který Android zatím nemá (Sláva vrátil 29. 11. revertem, dokud se neověří na zařízeních). Soubor
            // v src/prepis nahradí stejnojmenný soubor z core jen tady; app/ se tím nemění. Až přepis přijde do core,
            // kopii smazat.
            kotlin.srcDir(prepis)
            kotlin.exclude { el -> el.file.startsWith(jadro) && prepis.resolve(el.relativePath.pathString).isFile }
            kotlin.srcDir("src/nahrady")
            kotlin.srcDir("src/most")
            // síť, soubory a balíčky pro TV – iPhone je má po svém (Swift)
            kotlin.exclude(
                "TvSender.kt",
                "TvHint.kt",          // UDP ohlášení telefonu do TV LG (java.net), jen Android/PC
                "LoginServer.kt",
                "LogShare.kt",
                "SnapBatches.kt",
                "LgIpk.kt",
                "SamsungWgt.kt",
                "TvLog.kt",
                "TvSchop.kt",         // zkouška schopností TV (java.io.File) – iPhone má vlastní TvZpravy.schopnosti
                // AtvInstall.kt se překládá (od 26. 11. 2026, nahrání do Android TV z iPhonu) – BigInteger a ByteBuffer v src/nahrady
                // java.io.File a java.util.concurrent přímo (1.0.5) – jen pro Android, iPhone zatím bez historie titulků a aktualizace TV
                "ReadFeed.kt",
                "TvUpdate.kt",
                // java.net.Socket a java.util.concurrent (Android TV jako displej, 1.3.2) – iPhone displejem není
                "DisplayClient.kt",
                "DisplayFinder.kt",
                // šifrování (javax.crypto) a čtení ze soketu při nahrávání do TV LG – jen Android
                "LgWire.kt",
                "SealedData.kt",
                // doslovné řádky zdroje původního spojení (záplata pro Android) – iPhone ho nemá (29. 11. 2026)
                "PuvodniSpojeniZaplata.kt",
                // stopa pádu v nativní knihovně původního spojení (ByteBuffer s absolutními pozicemi) – jen Android
                "NativeTrace.kt",
            )
        }
        // jen pro iPhone / Mac: převod bajtů na NSData a náhoda od systému pro vlastní spojení s PS5 (src/apple/RpIos.kt)
        // (appleMain šablona hierarchie vytvoří až po tomto bloku – proto rovnou do každého cíle pro Apple)
        for (cil in listOf("iosArm64Main", "iosSimulatorArm64Main", "macosArm64Main")) getByName(cil).kotlin.srcDir("src/apple")
        val commonTest by getting {
            if (testy != null) kotlin.srcDir(testy)
            kotlin.srcDir("src/testy")
            // testy síťových a souborových částí a zpráv do TV (TvSender) – na iPhonu zatím ne
            kotlin.exclude(
                "AtvInstallTest.kt",
                // java.io / java.util.zip / javax.crypto a TvSender – jen pro Android
                "DisplayAliveTest.kt",
                "LgIpkPrepisTest.kt",
                // TvSender.phoneMessage jen na Androidu (test z ReCaption-data, 1.4-rc14)
                "HlaseniW8c273uvTest.kt",
                // java.lang.Integer, assertSame a LgInstall.manifest jen z JVM (testy z ReCaption-data, 26. 11. 2026)
                "LgInstallPrepisTest.kt",
                // ProcessBuilder (porovnání QR platby s ci/qr-platba.py v Pythonu) jen z JVM
                "SupportPaymentTest.kt",
                "XboxPrepisTest.kt",
                "LgWireTest.kt",
                "SamsungWgtPrepisTest.kt",
                // java.io.File (čte widget TV Samsung ze složky tizen/) – jen z JVM (ReCaption-data, 1. 12. 2026)
                "SamsungSetupTest.kt",
                "TextBandPrepisTest.kt",
                "DeeplTest.kt",
                "GameListJsonTest.kt",
                "LgInstallTest.kt",
                "LogShareTest.kt",
                "ObjectiveColorsTest.kt",
                "ObjectiveTest.kt",
                "PhoneLoginTest.kt",
                "PhoneScreenTest.kt",
                "SamsungTest.kt",
                "SnapBatchesTest.kt",
                "SpeakersAndChoicesTest.kt",
                "TvLookTest.kt",
                "TvPhoneMessageTest.kt",
                "HlaseniW8c273uvTest.kt",   // TvSender.phoneMessage – TvSender na iPhonu není
                "TvSenderTest.kt",
                "TvSettingsTest.kt",
                "ReportUploadTest.kt",
                "ReadFeedTest.kt",
                "TvUpdateTest.kt",
                // taky volají TvSender (phoneMessage/phoneOverMessage) nebo píšou soubory (java.io.File, getenv)
                "PhoneFollowTest.kt",
                "PhoneFreeSideTest.kt",
                "PruvodceTest.kt",
                // sloučeno z main 26. 11. 2026: displej po síti (Socket), java.io.File, assertThrows s ::class.java
                "DisplayClientTest.kt",
                "DisplayFinderTest.kt",
                "PhoneGateTest.kt",
                "PuvodniSpojeniZaplataTest.kt",
                "XboxTest.kt",   // java.nio v testu (iPhone Xbox nepoužívá)
                // java.io.File / System.getenv (čte soubory webu) a java.lang výjimky – jen JVM (1.4-rc24)
                "PruvodceSouladTest.kt",
                "AutoReportMinimalTest.kt",
                // Zkouška zařízení čte vzorek videa ze souboru (java.io.File); seznamy telefonu ve hře volají TvSender (1.4.4)
                "DeviceCheckTest.kt",
                "PhoneSeznamyTest.kt",
                "NativeTraceTest.kt",    // NativeTrace.kt je pro iPhone vyřazený (stopa pádu v nativní knihovně, jen Android)
                // TvHint.kt (UDP ohlášení do TV LG, java.net) je pro iPhone vyřazený – i jeho test
                "TvHintTest.kt",
                // TvSchop.kt (zkouška schopností TV, java.io.File) je pro iPhone vyřazený – i jeho test
                "TvSchopTest.kt",
                // TvUpdate.kt (balíčky pro TV ke stažení) je pro iPhone vyřazený – test kanálů ho volá
                "UpdateChannelsTest.kt",
            )
            dependencies { implementation(kotlin("test")) }
        }
    }
}
