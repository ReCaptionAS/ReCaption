plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Sestavení na PC s Windows (sestavit-na-pc.ps1): nativní část se tam přeložit nedá (OpenSSL chce
// linuxové nástroje), proto se vezme hotová z vydaného APK. -PnativniZ=<složka s <abi>/*.so>.
// Na GitHubu se nepoužívá, tam se nativní část překládá vždy.
val nativniZ: String? = (project.findProperty("nativniZ") as String?)?.takeIf { it.isNotBlank() }

// Sestavení pro Google Play (příprava, navrhy/google-play.md v soukromém repu): jen s -Pobchod=play přibude třetí
// druh sestavení „play“ vedle debug a release – bez vlastních aktualizací a bez oprávnění k instalaci balíčků
// (app/src/play/AndroidManifest.xml, Obchod.kt). Balíčky pro obchod (AAB):
//   ./gradlew bundleTelefonPlay bundleBoxPlay -Pobchod=play   → app/build/outputs/bundle/<varianta>Play/*.aab
// Bez -Pobchod=play se nic z toho nevytvoří a sestavení pro web (assemble…Release, build.yml) je stejné jako dřív.
val proPlay: Boolean = (project.findProperty("obchod") as String?) == "play"

android {
    namespace = "cz.recaption"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.recaption"
        minSdk = 26          // Android 8 a novější (prakticky všechny Android TV a boxy)
        targetSdk = 36
        versionCode = 399
        versionName = "1.4.3.11"

        // kanál APK (od 1.00-rc7, přání majitele – zkušební verze jen pro testery): „zkusebni“ = testerské APK z větví
        // (build.yml -Pkanal=zkusebni), jinak „latest“ (main, zaloha-…, místní sestavení). Čte Tester.kt z manifestu.
        // „pokusna“ (od 29. 11. 2026) = pokusné APK jen pro vybrané hráče, ručně -Pkanal=pokusna (skill vydani)
        manifestPlaceholders["kanal"] = when (project.findProperty("kanal") as String?) { "zkusebni" -> "zkusebni"; "pokusna" -> "pokusna"; else -> "latest" }

        // televize a boxy mají procesory ARM; emulátor při zkoušce x86 (-Pabis=x86)
        val abis = ((project.findProperty("abis") as String?) ?: "armeabi-v7a,arm64-v8a").split(",")
        // s -PabiApk (vydání na GitHubu) určují procesory dělené APK níž – abiFilters by se s nimi tloukly
        if (!project.hasProperty("abiApk")) ndk { abiFilters += abis }

        // spojení s PlayStationem: knihovna původního spojení (third_party/)
        if (nativniZ == null) externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DCHIAKI_ENABLE_TESTS=OFF", "-DCHIAKI_ENABLE_CLI=OFF", "-DCHIAKI_ENABLE_GUI=OFF",
                    "-DCHIAKI_ENABLE_SETSU=OFF", "-DCHIAKI_ENABLE_ANDROID=ON",
                    "-DCHIAKI_ENABLE_FFMPEG_DECODER=OFF", "-DCHIAKI_ENABLE_PI_DECODER=OFF",
                    "-DCHIAKI_LIB_ENABLE_OPUS=OFF", "-DCHIAKI_LIB_OPENSSL_EXTERNAL_PROJECT=ON",
                    "-DCHIAKI_LIB_JSONC_EXTERNAL_PROJECT=ON", "-DCHIAKI_LIB_MINIUPNPC_EXTERNAL_PROJECT=ON",
                    "-DCHIAKI_ENABLE_STEAM_SHORTCUT=OFF", "-DCHIAKI_ENABLE_STEAMDECK_NATIVE=OFF",
                    "-DANDROID_STL=c++_shared", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                    "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384",
                )
            }
        }
    }

    // Dvě varianty kvůli Play Protectu (1.3.1, přání majitele 25. 11. 2026, navrhy/ v soukromém repu):
    // appka jako jedno univerzální APK měla najednou SSH/ADB knihovny pro vzdálenou instalaci (JSch, dadb – jen
    // telefon instaluje ReCaption do TV) i Usnadnění + kreslení přes jinou aplikaci (jen Android TV/box jako
    // čtečka) – kombinace, co bezpečnostní heuristiky běžně označují jako podezřelou. "telefon" nemá JSch/dadb
    // ani Usnadnění, "box" nemá kameru ani JSch/dadb. Tichá aktualizace appky (REQUEST_INSTALL_PACKAGES,
    // UPDATE_PACKAGES_WITHOUT_USER_ACTION) zůstává v obou - ten jeden signál se takhle neodstraní.
    flavorDimensions += "cil"
    productFlavors {
        create("telefon") { dimension = "cil" }
        create("box") { dimension = "cil" }
    }

    // BuildConfig.FLAVOR čte NetInfo.isBoxFlavor() (AGP ho od verze 8 nejde generovat bez tohohle).
    buildFeatures { buildConfig = true }

    ndkVersion = "28.2.13676358"
    if (nativniZ == null) externalNativeBuild {
        cmake {
            version = "3.22.1"
            path = file("../third_party/chiaki-ng/CMakeLists.txt")
        }
    } else {
        sourceSets["main"].jniLibs.srcDir(nativniZ)
    }

    // Stálý podpis: všechny verze musí být podepsané stejným klíčem, jinak je televize nenainstaluje
    // přes starší verzi a uživatel přijde o spárování i nastavení. Klíč v repozitáři není a nesmí
    // být: sestavení na GitHubu ho rozbalí z tajného údaje RECAPTION_KEY_BASE64 do dočasného
    // souboru a jeho cestu předá v RECAPTION_KEY_FILE; heslo je v RECAPTION_KEY_PASSWORD.
    // Bez nich (např. sestavení mimo GitHub) se podepíše dočasným klíčem – takové APK nejde
    // nainstalovat přes vydanou verzi a sestavení ho nevydá.
    val signingPassword: String? = System.getenv("RECAPTION_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    val signingFile: File? = System.getenv("RECAPTION_KEY_FILE")?.takeIf { it.isNotBlank() }
        ?.let { File(it) }?.takeIf { it.isFile }
    val stableSigning = signingPassword != null && signingFile != null
    signingConfigs {
        if (stableSigning) create("stable") {
            storeFile = signingFile
            storeType = "pkcs12"
            storePassword = signingPassword
            keyAlias = "recaption"
            keyPassword = signingPassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (stableSigning) "stable" else "debug")
        }
        // stejné jako release (i podpis), liší se jen manifestem ze src/play
        if (proPlay) create("play") { initWith(getByName("release")) }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // nativní knihovny jsou v APK komprimované (menší soubor ke stažení)
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // s -PabiApk neplatí abiFilters – knihovny pro x86 (z ML Kit, WebRTC) by šly i do celého APK (75 MB místo 41)
            if (project.hasProperty("abiApk")) excludes += listOf("lib/x86/**", "lib/x86_64/**")
        }
    }

    // APK zvlášť pro každý procesor (od 1.00-rc23, přání majitele: rychlejší stahování a instalace aktualizace –
    // zhruba poloviční soubor). Jen s -PabiApk (build.yml, vydání): vznikne app-arm64-v8a-release.apk,
    // app-armeabi-v7a-release.apk a app-universal-release.apk (= ReCaption.apk pro web, Downloader a USB).
    // Aktualizace v aplikaci si bere soubor podle procesoru (Updater.apkFile). Bez -PabiApk jedno APK jako dřív.
    splits {
        abi {
            isEnable = project.hasProperty("abiApk")
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

// Google Play chce pro každý balíček téže aplikace jiné číslo verze (telefon a TV jsou dva balíčky jedné aplikace
// cz.recaption) a číslo nesmí být nižší než u verze z webu, ať jde z webu přejít bez odinstalace:
// číslo pro Play = versionCode × 10, TV o jedna víc (378 → telefon 3780, TV 3781). Aplikace sama dál počítá
// s BuildInfo.VERSION_CODE. Týká se jen sestavení „play“.
if (proPlay) androidComponents {
    onVariants(selector().withBuildType("play")) { v ->
        val kod = android.defaultConfig.versionCode!! * 10 + (if (v.flavorName == "box") 1 else 0)
        v.outputs.forEach { it.versionCode.set(kod) }
    }
}

// Naše úprava nativní části (bez zvuku a bez nativního dekodéru videa) se před sestavením
// zkopíruje na místo původní android/app v knihovně původního spojení.
val patchPuvodniSpojeni by tasks.registering(Copy::class) {
    from("src/main/cpp")
    into("../third_party/chiaki-ng/android/app")
}
tasks.named("preBuild") { dependsOn(patchPuvodniSpojeni) }

// Oprava jednoho místa v původním spojení, kde send() může trefit mezitím zavřený socket (EBADF, tester
// XB44-3PKC po hodině hraní) - záplata v core/ (testy v datech). Submodul se
// needituje přímo, záplata se zapojí vždy znovu při sestavení; na jiný tvar zdroje (nová verze
// knihovny) sestavení skončí chybou, ne potichu beze změny.
val patchTakion by tasks.registering {
    doLast {
        val file = rootProject.file("third_party/chiaki-ng/lib/src/takion.c")
        file.writeText(cz.recaption.core.PuvodniSpojeniZaplata.patch(file.readText()))
    }
}
tasks.named("preBuild") { dependsOn(patchTakion) }

// Aplikace pro televizi LG (webos/obchod/app) jako balíček .ipk přímo v APK: z telefonu nebo boxu
// jde nainstalovat do televize ve vývojářském režimu (LgInstaller.kt). Balíček skládá
// core/LgIpk.kt (přes buildSrc) stejně jako ares-package, jen s pevným datem 1. 1. 2000.
// Po sestavení se přečte zpět a porovná se zdroji. Výsledek: assets lg/receiver.ipk
// a lg/receiver-manifest.json (id, verze, velikost, sha256). Nic se necommituje.
val lgAssets = layout.buildDirectory.dir("generated/lgAssets")
// Služba na pozadí v TV LG (od aplikace v TV 1.6.11): webos/obchod/sluzba → usr/palm/services/cz.recaption.tv.sluzba.
// Přijme od telefonu jeho adresu, když ho TV sama v síti nenajde (titulky dál chodí spojením aplikace s telefonem).
fun lgSluzby(): Map<String, Map<String, ByteArray>> {
    val dir = rootProject.file("webos/obchod/sluzba")
    if (!dir.isDirectory) return emptyMap()
    val files = dir.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }
        .associate { it.relativeTo(dir).invariantSeparatorsPath to it.readBytes() }
    return mapOf("cz.recaption.tv.sluzba" to files)
}

val lgBalicek by tasks.registering {
    val src = rootProject.file("webos/obchod/app")
    inputs.dir(src)
    inputs.dir(rootProject.file("webos/obchod/sluzba"))
    outputs.dir(lgAssets)
    doLast {
        val files = src.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }
            .associate { it.relativeTo(src).invariantSeparatorsPath to it.readBytes() }
        val sluzby = lgSluzby()
        val ipk = cz.recaption.core.LgIpk.build(files, sluzby)
        val (id, version) = cz.recaption.core.LgIpk.verify(ipk, files, sluzby)
        require(id == cz.recaption.core.LgIpk.APP_ID) { "webos/obchod/app má jiné id: $id" }
        val out = lgAssets.get().dir("lg").asFile
        out.deleteRecursively(); out.mkdirs()
        out.resolve("receiver.ipk").writeBytes(ipk)
        out.resolve("receiver-manifest.json").writeText(cz.recaption.core.LgIpk.manifest(id, version, ipk))
        logger.lifecycle("LG: ${cz.recaption.core.LgIpk.fileName(id, version)} (${ipk.size} B)")
    }
}
android.sourceSets.getByName("main").assets.srcDir(lgAssets)
tasks.named("preBuild") { dependsOn(lgBalicek) }

// Zvláštní balíček pro obchod LG (od aplikace v TV 1.6.0, rozhodnutí majitele): týž webos/obchod/app, jen
// v platforma.js „obchod: true“ (bez čtverečku Podpořit – kvůli schválení). Záměna jen v balíčku, ne v repu.
// Spouští se ručně: ./gradlew :app:lgObchod → app/build/obchod/ReCaption-LG-obchod.ipk. Do APK ani vydání nejde.
val lgObchod by tasks.registering {
    val src = rootProject.file("webos/obchod/app")
    val outFile = layout.buildDirectory.file("obchod/ReCaption-LG-obchod.ipk")
    inputs.dir(src)
    inputs.dir(rootProject.file("webos/obchod/sluzba"))
    outputs.file(outFile)
    doLast {
        val files = src.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }
            .associate { it.relativeTo(src).invariantSeparatorsPath to it.readBytes() }.toMutableMap()
        val platforma = String(files.getValue("platforma.js"))
        require(Regex("obchod: false,").findAll(platforma).count() == 1) {
            "webos/obchod/app/platforma.js musí mít právě jednou „obchod: false,“"
        }
        files["platforma.js"] = platforma.replace("obchod: false,", "obchod: true,").toByteArray()
        val sluzby = lgSluzby()
        val ipk = cz.recaption.core.LgIpk.build(files, sluzby)
        val (id, version) = cz.recaption.core.LgIpk.verify(ipk, files, sluzby)
        require(id == cz.recaption.core.LgIpk.APP_ID) { "webos/obchod/app má jiné id: $id" }
        val out = outFile.get().asFile
        out.parentFile.mkdirs()
        out.writeBytes(ipk)
        logger.lifecycle("LG obchod: ${out.relativeTo(rootProject.projectDir)} – $id $version, bez čtverečku Podpořit (${ipk.size} B)")
    }
}

// Aplikace pro televize Samsung (tizen/app) jako NEPODEPSANÝ balíček .wgt v APK. Podepsat ho jde
// jen certifikátem Samsungu pro konkrétní televizi, proto ho průvodce (SamsungInstallActivity)
// jen uloží a podpis s nahráním nechá nástroji Samsungu. Skládá core/SamsungWgt.kt (přes buildSrc).
// Hlídá i to, že se společné soubory (app.js, style.css, index.html) ve webos/obchod/app
// a tizen/app nerozešly a že verze v platforma.js sedí s appinfo.json / config.xml.
// Výsledek: assets samsung/receiver.wgt a samsung/receiver-manifest.json. Nic se necommituje.
val samsungAssets = layout.buildDirectory.dir("generated/samsungAssets")
val samsungBalicek by tasks.registering {
    val src = rootProject.file("tizen/app")
    val lg = rootProject.file("webos/obchod/app")
    inputs.dir(src)
    inputs.dir(lg)
    outputs.dir(samsungAssets)
    doLast {
        fun read(dir: File) = dir.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }
            .associate { it.relativeTo(dir).invariantSeparatorsPath to it.readBytes() }
        val files = read(src)
        val lgFiles = read(lg)
        val diff = cz.recaption.core.SamsungWgt.sharedDiff(lgFiles, files)
        require(diff.isEmpty()) {
            "tizen/app se rozešel s webos/obchod/app: $diff – uprav oba stejně (zkopíruj soubor z webos/obchod/app do tizen/app)"
        }
        val (id, version) = cz.recaption.core.SamsungWgt.config(String(files.getValue("config.xml")))
        require(id == cz.recaption.core.SamsungWgt.APP_ID) { "tizen/app/config.xml má jiné id: $id" }
        cz.recaption.core.SamsungWgt.widgetId(String(files.getValue("config.xml"))).let { w ->
            require(w == cz.recaption.core.SamsungWgt.WIDGET_ID) { "tizen/app/config.xml má jiné id widgetu: $w" }
        }
        require(cz.recaption.core.SamsungWgt.platformVersion(String(files.getValue("platforma.js"))) == version) {
            "tizen/app: verze v platforma.js nesedí s config.xml ($version)"
        }
        val lgVersion = cz.recaption.core.LgIpk.appInfo(String(lgFiles.getValue("appinfo.json"))).second
        require(cz.recaption.core.SamsungWgt.platformVersion(String(lgFiles.getValue("platforma.js"))) == lgVersion) {
            "webos/obchod/app: verze v platforma.js nesedí s appinfo.json ($lgVersion)"
        }
        val wgt = cz.recaption.core.SamsungWgt.build(files)
        cz.recaption.core.SamsungWgt.verify(wgt, files)
        val out = samsungAssets.get().dir("samsung").asFile
        out.deleteRecursively(); out.mkdirs()
        out.resolve("receiver.wgt").writeBytes(wgt)
        out.resolve("receiver-manifest.json").writeText(cz.recaption.core.SamsungWgt.manifest(id, version, wgt))
        logger.lifecycle("Samsung: ${cz.recaption.core.SamsungWgt.fileName(version)} (${wgt.size} B)")
    }
}
android.sourceSets.getByName("main").assets.srcDir(samsungAssets)
tasks.named("preBuild") { dependsOn(samsungBalicek) }

dependencies {
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // QR kód s přihlašovací adresou Sony (přihlášení účtem PlayStation přes telefon)
    implementation("com.google.zxing:core:3.5.3")

    // Instalace aplikace do televize LG ve vývojářském režimu (SSH/SFTP, udržovaná větev JSch) - jen "telefon"
    // (1.3.1: Play Protect, viz flavorDimensions výš) - LgInstaller.kt/AtvInstaller.kt jsou proto ve
    // vlastním zdrojovém adresáři src/telefon, ne v src/main.
    "telefonImplementation"("com.github.mwiede:jsch:2.28.8")

    // Nahrání do Android TV z telefonu přes ladění po síti (ADB, port 5555) – mobile.dev dadb,
    // čisté Kotlin, Apache 2.0, s okio asi 0,4 MB (navrhy/instalace-android-tv.md, AtvInstaller.kt) - jen "telefon"
    "telefonImplementation"("dev.mobile:dadb:2.0.0")

    // Xbox: příjem obrazu z konzole přes vzdálené hraní (WebRTC; Google libwebrtc v sestavení
    // od Stream, BSD/Apache 2.0). Do APK jdou jen procesory ARM (abiFilters výše).
    implementation("io.getstream:stream-webrtc-android:1.3.7")

    testImplementation("junit:junit:4.13.2")
    // AtvInstallTest (obě varianty appky) ověřuje core/AtvInstall.adbPublicKey proti skutečnému výstupu dadb –
    // testy se nebalí do APK, takže tahle závislost nejde proti důvodu, proč je "dadb" jen v telefonImplementation výš.
    testImplementation("dev.mobile:dadb:2.0.0")
}
