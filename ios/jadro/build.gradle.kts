// Společná logika ReCaptionu (app/src/main/java/cz/recaption/core) přeložená pro iPhone (Kotlin/Native).
// Soubory z Androidu se berou beze změny; co v nich je jen pro Javu, nahrazují soubory v src/nahrady.
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins { kotlin("multiplatform") version "2.0.21" }

val jadro = rootDir.resolve("../../app/src/main/java/cz/recaption/core")
// Testy logiky z Androidu jsou od 26. 11. 2026 v soukromém repu ReCaption-data (testy/src/test/kotlin/cz/recaption/core):
// cesta v proměnné RECAPTION_TESTY (ios.yml ji nastaví po stažení), jinak ReCaption-data vedle tohoto repa. Bez nich
// běží jen testy v src/testy.
val testy: File? = (System.getenv("RECAPTION_TESTY")?.let { file(it) }
    ?: rootDir.resolve("../../../Recaption-data/testy/src/test/kotlin/cz/recaption/core")).takeIf { it.isDirectory }

kotlin {
    // Linux jen pro překlad a testy bez Macu (cloudové sezení); pro iPhone framework Jadro (statický) do Xcode
    linuxX64()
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
            kotlin.srcDir("src/nahrady")
            kotlin.srcDir("src/most")
            // síť, soubory a balíčky pro TV – iPhone je má po svém (Swift)
            kotlin.exclude(
                "TvSender.kt",
                "LoginServer.kt",
                "LogShare.kt",
                "SnapBatches.kt",
                "LgIpk.kt",
                "SamsungWgt.kt",
                "TvLog.kt",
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
            )
        }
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
                "XboxPrepisTest.kt",
                "LgWireTest.kt",
                "SamsungWgtPrepisTest.kt",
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
<<<<<<< HEAD
<<<<<<< HEAD
                "HlaseniW8c273uvTest.kt",
=======
                "HlaseniW8c273uvTest.kt",   // TvSender.phoneMessage – TvSender na iPhonu není
>>>>>>> novy/ios-pruvodce
=======
                "HlaseniW8c273uvTest.kt",   // TvSender.phoneMessage – iPhone má zprávy do TV ve Swiftu
>>>>>>> novy/ios-xbox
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
                "ChiakiPatchTest.kt",
<<<<<<< HEAD
                "XboxTest.kt",   // java.nio v testu (iPhone Xbox nepoužívá)
                "HlaseniW8c273uvTest.kt",   // volá TvSender.phoneMessage – TvSender je na iPhonu jen náhrada
=======
                "XboxTest.kt",   // java.nio v testu (logiku Xboxu na iPhonu hlídá XboxIosTest)
>>>>>>> novy/ios-xbox
            )
            dependencies { implementation(kotlin("test")) }
        }
    }
}
