# Jednorázová příprava čtečky pro počítač (Windows). Nic neinstaluje do systému – vše jde do
# složky %LOCALAPPDATA%\ReCaptionTools (asi 0,6 GB):
#   - Python prostředí s knihovnami pro čtení textu a překlad,
#   - překladový model angličtina → zvolený jazyk (Argos, běží bez internetu).
# Potřebuje nainstalovaný Python 3.10+ a Javu 17 (proměnná JAVA_HOME).
#
#   powershell -File pc\priprava.ps1 [-Jazyk cs]
#   -BezSestaveni   jen knihovny a model (tak ji spouští okno aplikace – sestavená už je)
#   -Python CESTA   Python s knihovnami už je (balíček ke stažení ReCaption-PC.zip) – stáhne se jen model
param([string]$Jazyk = "cs", [switch]$BezSestaveni, [string]$Python = "")
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
$slozka = "$env:LOCALAPPDATA\ReCaptionTools"
New-Item -ItemType Directory -Force "$slozka\modely" | Out-Null

if (-not $Python) {
    if (-not (Test-Path "$slozka\venv\Scripts\python.exe")) { python -m venv "$slozka\venv" }
    & "$slozka\venv\Scripts\python.exe" -m pip install -q ctranslate2 subword-nmt sacremoses rapidocr-onnxruntime pillow
}

# Úplný model? Stejné soubory jako ModelArgos.kt (hlášení SYNE-GT35: chyběl bpe.model, čtení se nespustilo).
function Test-Model([string]$cesta) {
    $balik = Get-ChildItem $cesta -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $balik) { return $false }
    foreach ($s in "bpe.model", "model\model.bin") {
        $f = Join-Path $balik.FullName $s
        if (-not (Test-Path $f -PathType Leaf) -or (Get-Item $f).Length -eq 0) { return $false }
    }
    $slovnik = Get-ChildItem (Join-Path $balik.FullName "model") -File -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like "*vocabulary*" -and $_.Length -gt 0 }
    return [bool]$slovnik
}

$model = "$slozka\modely\en_$Jazyk"
if ((Test-Path $model) -and -not (Test-Model $model)) {
    Write-Host "Překladový model je neúplný – stáhne se znovu."
    Remove-Item $model -Recurse -Force
}
if (-not (Test-Path $model)) {
    # stahuje se do dočasné složky; do modely\en_<jazyk> až úplný model
    $docasne = "$slozka\modely\stahovani-" + [guid]::NewGuid().ToString("N").Substring(0, 8)
    New-Item -ItemType Directory $docasne | Out-Null
    try {
        $seznam = Invoke-RestMethod "https://raw.githubusercontent.com/argosopentech/argospm-index/main/index.json"
        $balik = $seznam | Where-Object { $_.from_code -eq "en" -and $_.to_code -eq $Jazyk } | Select-Object -First 1
        if (-not $balik) { throw "Pro jazyk '$Jazyk' překladový model není." }
        Invoke-WebRequest $balik.links[0] -OutFile "$docasne\model.zip"
        Expand-Archive "$docasne\model.zip" -DestinationPath "$docasne\model" -Force
        if (-not (Test-Model "$docasne\model")) { throw "Stažený překladový model je neúplný." }
        Move-Item "$docasne\model" $model
    } finally {
        Remove-Item $docasne -Recurse -Force -ErrorAction SilentlyContinue
    }
}
if ($BezSestaveni) { Write-Host "Hotovo."; exit 0 }
& "$PSScriptRoot\..\gradlew.bat" -p $PSScriptRoot installDist --console=plain -q
Write-Host "Hotovo. Spuštění: powershell -File pc\spustit.ps1 [-Okno chiaki]"
