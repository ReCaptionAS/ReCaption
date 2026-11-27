# Ladění vzhledu a chování ReCaptionu 'živě' na skutečné Android TV z počítače s Windows.
# Návod pro lidi: ReCaption-data/dokumenty/ladeni-na-tv.md, postup pro Clauda: skill ladeni-na-tv.
#
#   .\ci\ladeni-tv.ps1 pripojit 192.168.1.50        spojí se s TV (ladění po síti), adresa se zapamatuje
#   .\ci\ladeni-tv.ps1 sparovat 192.168.1.50:37123 -Kod 123456
#                                                   jen TV s 'Bezdrátovým laděním' (párovací kód z TV)
#   .\ci\ladeni-tv.ps1 zrcadlit                     obraz TV v okně na PC (scrcpy), ovládání myší a klávesnicí
#   .\ci\ladeni-tv.ps1 sestavit                    jen sestaví ladicí APK (bez TV)
#   .\ci\ladeni-tv.ps1 nahrat [-Stranka Titulky]    sestaví ladicí ReCaption pro TV (varianta box) a nahraje ho
#   .\ci\ladeni-tv.ps1 otevrit -Stranka Nastaveni   otevře v TV danou obrazovku
#   .\ci\ladeni-tv.ps1 snimek                       uloží snímek obrazovky TV (pro Clauda) do zaznamy\ladeni
#   .\ci\ladeni-tv.ps1 zaznam                       uloží záznam událostí appky (logcat) do zaznamy\ladeni
#   .\ci\ladeni-tv.ps1 vse [-Stranka …]             nahrat + otevrit + snimek najednou (po každé změně kódu)
#
# Stránky (-Stranka): Domu, Titulky, Konzole, Napoveda, Nastaveni, Pruvodce0 … Pruvodce9 (krok průvodce),
# Samsung (průvodce TV Samsung), Xbox (stránka konzole Xbox). Otevírání stránek umí jen ladicí sestavení
# (stejně jako zkouška v emulátoru – parametry page / wizard v MainActivity).
#
# Podpis: ladicí sestavení se podepisuje ladicím klíčem tohoto PC (%USERPROFILE%\.android\debug.keystore,
# Android SDK si ho vyrobí sám). Stálý klíč ReCaptionu se nepoužívá ani nehledá. Ostrou appku z GitHubu proto
# ladicí verze nepřepíše – napoprvé je potřeba ostrou odinstalovat (-OdinstalovatOstrou, přijde se o spárování
# PS5 a nastavení appky v TV). Zpět na ostrou: odinstalovat ladicí a nainstalovat ReCaption TV z webu.
#
# Nativní část (spojení s PlayStationem) se na Windows nepřekládá – vezme se z vydaného APK na
# recaption.pages.dev (stačí jednou na každé vydání). Nepotřebuje GitHub ani přihlášení.

param(
    [Parameter(Position = 0)]
    [ValidateSet('pripojit', 'sparovat', 'zrcadlit', 'sestavit', 'nahrat', 'otevrit', 'snimek', 'zaznam', 'vse', 'stav')]
    [string]$Akce = 'stav',
    [Parameter(Position = 1)][string]$Tv,
    [string]$Stranka,
    [string]$Kod,
    [string]$Nazev,
    [switch]$OdinstalovatOstrou
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
Set-Location $repo
$balik = 'cz.recaption'
$nastaveni = "$env:USERPROFILE\.recaption"
$adresaSoubor = "$nastaveni\ladeni-tv.txt"
$slozkaSnimku = Join-Path $repo 'zaznamy\ladeni'

# ---------- nástroje ----------
if (-not $env:JAVA_HOME) {
    $jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -ErrorAction SilentlyContinue |
        Where-Object Name -like 'jdk-17*' | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
}
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;" +
    [Environment]::GetEnvironmentVariable('Path', 'User') + ';' +
    [Environment]::GetEnvironmentVariable('Path', 'Machine')

function Najdi-Adb {
    $a = Get-Command adb -ErrorAction SilentlyContinue
    if ($a) { return $a.Source }
    throw "Chybí adb (Android SDK Platform-Tools). Postup instalace: ReCaption-data/dokumenty/ladeni-na-tv.md, krok 1."
}
$adb = Najdi-Adb
# scrcpy má vlastní adb; dvě různé verze adb se navzájem odpojují – scrcpy proto dostane tentýž adb
$env:ADB = $adb

# Windows PowerShell 5.1 by s ErrorActionPreference = Stop bral každý řádek adb na chybovém výstupu (např.
# „daemon not running; starting now“) jako chybu – výstup se proto vrací jako obyčejný text
function Adb { $ErrorActionPreference = 'Continue'; & $adb @args 2>&1 | ForEach-Object { "$_" } }
# Server adb se musí spustit napřed a mimo zachytávání výstupu: spuštěný uvnitř `2>&1 | …` zdědí rouru
# a PowerShell pak na konec výstupu čeká navždy. (Start-Process -Wait taky ne – čeká i na server na pozadí.)
# Každý proces spuštěný z PowerShellu zdědí i jeho výstup – server adb by tak držel rouru, kterou výstup skriptu
# čte Claude, a příkaz by nikdy neskončil. Server se proto spustí přes WMI (úplně samostatný proces).
function Server-Bezi {
    $c = New-Object Net.Sockets.TcpClient
    try { $c.Connect('127.0.0.1', 5037); return $true } catch { return $false } finally { $c.Close() }
}
if (-not (Server-Bezi)) {
    Invoke-CimMethod Win32_Process -MethodName Create -Arguments @{ CommandLine = "`"$adb`" start-server" } | Out-Null
    $konec = (Get-Date).AddSeconds(15)
    while (-not (Server-Bezi) -and (Get-Date) -lt $konec) { Start-Sleep -Milliseconds 300 }
    if (-not (Server-Bezi)) { throw "Nepodařilo se spustit adb (server na portu 5037)." }
}
function Spustit { $ErrorActionPreference = 'Continue'; $p, $zbytek = $args; & $p @zbytek 2>&1 | ForEach-Object { "$_" } | Out-Host }

# ---------- adresa TV ----------
if (-not $Tv -and (Test-Path $adresaSoubor)) { $Tv = (Get-Content $adresaSoubor -Raw).Trim() }
if ($Tv -and $Tv -notmatch ':\d+$' -and $Akce -ne 'sparovat') { $Tv = "${Tv}:5555" }

function Pripojit {
    if (-not $Tv) { throw "Zadejte adresu TV, např.:  .\ci\ladeni-tv.ps1 pripojit 192.168.1.50" }
    $stav = (Adb -s $Tv get-state)
    if ("$stav".Trim() -ne 'device') {
        Write-Host "Připojuji TV $Tv…"
        $out = (Adb connect $Tv | Out-String).Trim()
        Write-Host "  $out"
        if ($out -match 'cannot connect|failed to connect|refused|timed out') {
            throw "TV $Tv neodpovídá. V TV zapnout Pro vývojáře → Ladění po síti (USB ladění), TV a PC ve stejné síti."
        }
        $konec = (Get-Date).AddSeconds(90)
        $hlaseno = $false
        while ((Get-Date) -lt $konec) {
            $s = "$(Adb -s $Tv get-state)".Trim()
            if ($s -eq 'device') { break }
            if (-not $hlaseno -and $s -match 'unauthorized|authenticat') {
                Write-Host "  V TV potvrdit 'Povolit ladění?' (zaškrtnout Vždy povolit z tohoto počítače) – čekám…"
                $hlaseno = $true
            }
            Start-Sleep -Seconds 2
            if ($s -match 'offline|not found') { Adb connect $Tv | Out-Null }
        }
        if ("$(Adb -s $Tv get-state)".Trim() -ne 'device') { throw "TV ladění nepovolila (nebo se odpojila)." }
    }
    New-Item -ItemType Directory -Force $nastaveni | Out-Null
    Set-Content $adresaSoubor $Tv
    $env:ANDROID_SERIAL = $Tv   # všechny další příkazy adb jdou jen do téhle TV
    $model = "$(Adb shell getprop ro.product.model)".Trim()
    $android = "$(Adb shell getprop ro.build.version.release)".Trim()
    Write-Host "TV $Tv · připojeno ($model, Android $android)"
}

function Verze-V-Tv {
    $d = (Adb shell dumpsys package $balik | Out-String)
    if ($d -notmatch 'versionName=(\S+)') { return $null }
    $jmeno = $Matches[1]
    $ladici = $d -match 'pkgFlags=\[[^\]]*DEBUGGABLE'
    return [pscustomobject]@{ Verze = $jmeno; Ladici = $ladici }
}

# ---------- sestavení ----------
function Nativni-Cast {
    # majitel už ji má ze sestavit-na-pc.ps1 – použije se stejná (nic se nestahuje znovu)
    if (Test-Path "$nastaveni\nativni\lib\arm64-v8a\libchiaki-jni.so") { return "$nastaveni\nativni\lib" }
    $cil = "$nastaveni\nativni-ladeni"
    $stamp = "$cil\vydani.txt"
    $vydani = (Invoke-WebRequest -UseBasicParsing 'https://recaption.pages.dev/d/latest/version.txt').Content
    if ($vydani -is [byte[]]) { $vydani = [Text.Encoding]::UTF8.GetString($vydani) }
    $vydani = "$vydani".Trim()
    if ((Test-Path $stamp) -and (Get-Content $stamp -Raw).Trim() -eq $vydani -and (Test-Path "$cil\lib")) { return "$cil\lib" }
    Write-Host "Stahuji nativní část z vydané verze ($vydani, asi 40 MB, jen poprvé)…"
    Remove-Item -Recurse -Force $cil -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force $cil | Out-Null
    $apk = "$cil\vydane.apk"
    $ProgressPreference = 'SilentlyContinue'
    Invoke-WebRequest -UseBasicParsing 'https://recaption.pages.dev/d/latest/TestPreklad.apk' -OutFile $apk
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead($apk)
    try {
        $nase = 'libchiaki-jni.so', 'libc++_shared.so'
        foreach ($e in $zip.Entries | Where-Object { $_.FullName -like 'lib/*/*.so' -and $nase -contains $_.Name }) {
            $soubor = Join-Path "$cil\lib" ($e.FullName.Substring(4) -replace '/', '\')
            New-Item -ItemType Directory -Force (Split-Path $soubor) | Out-Null
            [IO.Compression.ZipFileExtensions]::ExtractToFile($e, $soubor, $true)
        }
    } finally { $zip.Dispose() }
    Remove-Item $apk
    Set-Content $stamp $vydani
    return "$cil\lib"
}

function Sestavit {
    if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
        throw "Chybí Java 17 (Temurin). Postup instalace: ReCaption-data/dokumenty/ladeni-na-tv.md, krok 1."
    }
    if (-not (Test-Path "$env:ANDROID_HOME\platforms")) {
        throw "Chybí Android SDK v $env:ANDROID_HOME. Postup instalace: ReCaption-data/dokumenty/ladeni-na-tv.md, krok 1."
    }
    # sestavení zapisuje drobnou opravu do zdroje chiaki-ng (patchTakion) – submodul musí být stažený
    if (-not (Test-Path 'third_party\chiaki-ng\lib\src\takion.c')) {
        Write-Host "Stahuji knihovnu chiaki-ng (jen poprvé)…"
        # nepovedené sestavení bez submodulu tam nechá jen kopii app/src/main/cpp (patchChiaki) – ta se smaže
        if ((Test-Path 'third_party\chiaki-ng') -and -not (Test-Path 'third_party\chiaki-ng\.git')) {
            Remove-Item -Recurse -Force 'third_party\chiaki-ng'
        }
        Spustit git submodule update --init third_party/chiaki-ng
        if ($LASTEXITCODE -ne 0) { throw "Stažení knihovny chiaki-ng selhalo (git submodule update --init)." }
    }
    $lib = Nativni-Cast
    $start = Get-Date
    Write-Host "Sestavuji ladicí ReCaption pro TV (varianta box)…"
    # ladicí sestavení: jen ARM (TV), podpis ladicím klíčem tohoto PC; stálý klíč se sem nepředává
    Remove-Item Env:RECAPTION_KEY_FILE, Env:RECAPTION_KEY_PASSWORD -ErrorAction SilentlyContinue
    Spustit .\gradlew.bat assembleBoxDebug "-PnativniZ=$lib" -q
    if ($LASTEXITCODE -ne 0) { throw "Sestavení selhalo (chyba je vypsaná výš)." }
    $apk = Get-ChildItem 'app\build\outputs\apk\box\debug\*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $apk) { throw "Sestavení nevytvořilo APK." }
    Write-Host ("Sestaveno za {0:N0} s" -f ((Get-Date) - $start).TotalSeconds)
    return $apk.FullName
}

function Nahrat {
    $apk = Sestavit
    $ted = Verze-V-Tv
    if ($ted -and -not $ted.Ladici) {
        if (-not $OdinstalovatOstrou) {
            throw ("V TV je ostrý ReCaption $($ted.Verze). Ladicí verze ho nepřepíše (jiný podpis). " +
                "Po odinstalaci zmizí spárování PS5 a nastavení appky v TV. Kdo s tím souhlasí, spustí znovu s -OdinstalovatOstrou.")
        }
        Write-Host "Odinstalovávám ostrý ReCaption $($ted.Verze) (spárování a nastavení v TV se smažou)…"
        Adb uninstall $balik | Out-Null
    }
    Write-Host "Nahrávám do TV…"
    $out = (Adb install -r -t $apk | Out-String).Trim()
    if ($out -notmatch 'Success') {
        if ($out -match 'UPDATE_INCOMPATIBLE|signatures do not match') {
            throw "V TV je ReCaption s jiným podpisem (např. ladicí z jiného PC). Spustit znovu s -OdinstalovatOstrou."
        }
        throw "Nahrání selhalo: $out"
    }
    Write-Host "Nahráno · $((Verze-V-Tv).Verze) (ladicí)"
    if (-not $Stranka) { Adb shell monkey -p $balik -c android.intent.category.LEANBACK_LAUNCHER 1 | Out-Null }
}

# ---------- obrazovky ----------
function Otevrit {
    $s = if ($Stranka) { $Stranka } else { 'Domu' }
    $extra = switch -Regex ($s) {
        '^(Domu|HOME)$'          { @('--es', 'page', 'HOME') }
        '^(Titulky|LOOK)$'       { @('--es', 'page', 'LOOK') }
        '^(Konzole|PS5)$'        { @('--es', 'page', 'PS5') }
        '^(Napoveda|HELP)$'      { @('--es', 'page', 'HELP') }
        '^(Nastaveni|SETTINGS)$' { @('--es', 'page', 'SETTINGS') }
        '^Pruvodce(\d)$'         { @('--ei', 'wizard', $Matches[1]) }
        '^Samsung$'              { @('--es', 'open', 'samsung') }
        '^Xbox$'                 { @('--es', 'console', 'xbox') }
        default { throw "Neznámá stránka '$s'. Možnosti: Domu, Titulky, Konzole, Napoveda, Nastaveni, Pruvodce0–9, Samsung, Xbox." }
    }
    $ted = Verze-V-Tv
    if (-not $ted) { throw "ReCaption v TV není – nejdřív:  .\ci\ladeni-tv.ps1 nahrat" }
    if (-not $ted.Ladici) { Write-Warning "V TV je ostrá verze – otevírání stránek umí jen ladicí, otevře se jen appka." }
    Adb shell am start -n "$balik/.MainActivity" @extra | Out-Null
    Write-Host "Otevřeno · $s"
}

function Snimek {
    New-Item -ItemType Directory -Force $slozkaSnimku | Out-Null
    $jmeno = if ($Nazev) { $Nazev -replace '[^\w-]', '_' } else { 'snimek-' + (Get-Date -Format 'HHmmss') }
    $soubor = Join-Path $slozkaSnimku "$jmeno.png"
    # exec-out > soubor v PowerShellu rozbije binární data – snímek se proto uloží v TV a stáhne
    Adb shell screencap -p /sdcard/recaption-snimek.png | Out-Null
    Adb pull /sdcard/recaption-snimek.png $soubor | Out-Null
    Adb shell rm /sdcard/recaption-snimek.png | Out-Null
    if (-not (Test-Path $soubor)) { throw "Snímek se nepodařilo stáhnout." }
    Copy-Item $soubor (Join-Path $slozkaSnimku 'posledni.png') -Force
    Write-Host "Snímek: $soubor"
    Write-Host "  (obraz z HDMI bývá na snímku černý – TV ho nedovolí zachytit; appka a pruh vidět jsou)"
}

function Zaznam {
    New-Item -ItemType Directory -Force $slozkaSnimku | Out-Null
    $soubor = Join-Path $slozkaSnimku ('zaznam-' + (Get-Date -Format 'HHmmss') + '.txt')
    $procesId = "$(Adb shell pidof $balik)".Trim()
    if ($procesId) { Adb logcat -d -t 800 --pid=$procesId | Set-Content -Encoding UTF8 $soubor }
    else { Adb logcat -d -t 800 | Set-Content -Encoding UTF8 $soubor }
    Copy-Item $soubor (Join-Path $slozkaSnimku 'posledni-zaznam.txt') -Force
    Write-Host "Záznam: $soubor"
}

function Zrcadlit {
    $sc = Get-Command scrcpy -ErrorAction SilentlyContinue
    if (-not $sc) {
        $kandidat = Get-ChildItem "$env:USERPROFILE", "$env:LOCALAPPDATA\Microsoft\WinGet\Packages", 'C:\Program Files' `
            -Filter scrcpy.exe -Recurse -Depth 3 -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($kandidat) { $sc = $kandidat.FullName } else {
            throw "Chybí scrcpy. Instalace:  winget install --exact Genymobile.scrcpy  (nebo ReCaption-data/dokumenty/ladeni-na-tv.md)"
        }
    } else { $sc = $sc.Source }
    # bez zvuku (zvuk z TV na PC není potřeba a starší TV ho neumí), menší obraz = plynulé i po Wi-Fi
    Start-Process $sc -ArgumentList @('-s', $Tv, '--no-audio', '--max-size', '1280', '--max-fps', '30',
        '--video-bit-rate', '4M', '--stay-awake', '--window-title', "ReCaption TV $Tv")
    Write-Host "Zrcadlení · okno 'ReCaption TV $Tv' (zavřít = konec, ovládání: myš, šipky, Esc = Zpět)"
}

# ---------- akce ----------
switch ($Akce) {
    'sparovat' {
        if (-not $Tv -or -not $Kod) { throw "Zadat adresu z obrazovky párování a kód:  .\ci\ladeni-tv.ps1 sparovat 192.168.1.50:37123 -Kod 123456" }
        Adb pair $Tv $Kod
        Write-Host "Teď  .\ci\ladeni-tv.ps1 pripojit <adresa:port z obrazovky Bezdrátové ladění (ne párovací)>"
    }
    'pripojit' { Pripojit }
    'stav' {
        Pripojit
        $v = Verze-V-Tv
        if ($v) { Write-Host ("ReCaption v TV · {0}{1}" -f $v.Verze, $(if ($v.Ladici) { ' (ladicí)' } else { ' (ostrá)' })) }
        else { Write-Host 'ReCaption v TV · není' }
    }
    'zrcadlit' { Pripojit; Zrcadlit }
    'sestavit' { Write-Host "APK: $(Sestavit)" }
    'nahrat'   { Pripojit; Nahrat; if ($Stranka) { Start-Sleep -Seconds 2; Otevrit } }
    'otevrit'  { Pripojit; Otevrit }
    'snimek'   { Pripojit; Snimek }
    'zaznam'   { Pripojit; Zaznam }
    'vse'      { Pripojit; Nahrat; Start-Sleep -Seconds 2; Otevrit; Start-Sleep -Seconds 3; Snimek }
}
