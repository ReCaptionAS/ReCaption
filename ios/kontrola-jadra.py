#!/usr/bin/env python3
# Kontrola společného jádra (app/src/main/java/cz/recaption/core + ios/jadro/src/most) před buildem iPhonu – najde to,
# co Kotlin pro iPhone neumí, dřív než Codemagic (build trvá ~25 min). Spustit z kořene repa: python ios/kontrola-jadra.py
# Hlavně po sloučení main do větve iPhonu (přibývají soubory jen pro Android) a po úpravě jádra.
#
# Hlídá:
#  - třídy z java.* / javax.*, které náhrady v ios/jadro/src/nahrady nemají (Socket, File, ByteBuffer, concurrent…),
#  - TvSender.* kromě json (na iPhonu je jen náhrada s json),
#  - regulární výrazy, které Kotlin pro iPhone neumí (\p{N}, Regex.escape → \Q…\E),
#  - testy jádra se stejnými věcmi (a ::class.java, System.getenv), které nejsou ve vyřazených testech.
# Soubory a testy vyřazené v ios/jadro/build.gradle.kts se přeskočí. Konec s chybou = něco opravit nebo vyřadit.
import glob, os, re, sys

KOREN = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
os.chdir(KOREN)
gradle = open('ios/jadro/build.gradle.kts', encoding='utf-8').read()
vyrazene = set(re.findall(r'"(\w+\.kt)"', gradle))

nahrady = set()
for f in glob.glob('ios/jadro/src/nahrady/java/*.kt'):
    balik = None
    for radek in open(f, encoding='utf-8'):
        m = re.match(r'package (java\.\w+)', radek)
        if m: balik = m.group(1)
        m = re.match(r'\s*(?:internal |private |public |open |abstract )*(?:class|object|typealias|interface)\s+(\w+)', radek)
        if m and balik: nahrady.add(balik + '.' + m.group(1))

JAVA = re.compile(r'\b(?:java|javax)\.[a-z]+(?:\.[a-z]+)*\.[A-Z]\w*')
TV = re.compile(r'TvSender\.(?!json\b)([A-Za-z_]\w*)')
chyby = []

def projdi(soubor, test):
    s = open(soubor, encoding='utf-8').read()
    # komentáře pryč, ať se nehlásí zmínky v dokumentaci
    s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
    s = re.sub(r'//[^\n]*', '', s)
    najdene = {j for j in JAVA.findall(s) if j not in nahrady}
    najdene |= {'TvSender.' + t for t in TV.findall(s) if t != 'kt'}
    if re.search(r'\\\\p\{N\}|\\p\{N\}', s): najdene.add('\\p{N}')
    if 'Regex.escape' in s and not test: najdene.add('Regex.escape (zkontrolovat, jestli se nespojuje do (?i: …)')
    if test:
        if '::class.java' in s: najdene.add('::class.java')
        if 'System.getenv' in s: najdene.add('System.getenv')
    if najdene: chyby.append((soubor, sorted(najdene)))

# core/rp = vlastní spojení s PS5 (od 29. 11. 2026 i na iPhonu)
# ios/jadro/src/prepis = kopie souborů core jen pro iPhone (přepis, vlastní spojení s PS5); stejnojmenný soubor z core se pro iPhone nepřekládá
PREPIS = 'ios/jadro/src/prepis'
prepis = {os.path.relpath(f, PREPIS) for f in glob.glob(PREPIS + '/**/*.kt', recursive=True)}
for f in sorted(glob.glob('app/src/main/java/cz/recaption/core/*.kt')) + sorted(glob.glob('app/src/main/java/cz/recaption/core/rp/*.kt')):
    if os.path.basename(f) not in vyrazene and os.path.relpath(f, 'app/src/main/java/cz/recaption/core') not in prepis: projdi(f, False)
for f in sorted(glob.glob(PREPIS + '/**/*.kt', recursive=True)) + sorted(glob.glob('ios/jadro/src/most/*.kt')):
    if os.path.basename(f) not in vyrazene: projdi(f, False)
# testy jádra jsou od 26. 11. 2026 v soukromém ReCaption-data (RECAPTION_TESTY, jinak ReCaption-data vedle repa); bez nich se přeskočí
# z pracovní kopie (.claude/worktrees/…) není ReCaption-data o složku výš – najít ho vedle hlavního repa (git common dir)
import subprocess
def _data():
    try:
        common = subprocess.run(['git', 'rev-parse', '--git-common-dir'], capture_output=True, text=True).stdout.strip()
        return os.path.join(os.path.dirname(os.path.abspath(common)), '..', 'Recaption-data')
    except Exception:
        return os.path.join('..', 'Recaption-data')
TESTY = os.environ.get('RECAPTION_TESTY') or os.path.join(_data(), 'testy', 'src', 'test', 'kotlin', 'cz', 'recaption', 'core')
if not os.path.isdir(TESTY): print('pozor: testy z ReCaption-data nenalezeny (' + TESTY + ') – zkontrolovány jen soubory jádra')
# objekty a třídy ze souborů jádra vyřazených pro iPhone – test, který je volá, se pro iPhone nepřeloží (29. 11. 2026:
# TvHintTest, UpdateChannelsTest a PhoneSeznamyTest prošly kontrolou a spadl by až překlad testů v Codemagicu)
JEN_ANDROID = set()
for f in glob.glob('app/src/main/java/cz/recaption/core/*.kt'):
    if os.path.basename(f) in vyrazene and os.path.basename(f) != 'TvSender.kt':   # TvSender hlídá TV výš (json má náhradu)
        for m in re.finditer(r'^(?:internal |private |data |sealed |enum |abstract |open )*(?:class|object|interface)\s+(\w+)', open(f, encoding='utf-8').read(), re.M):
            JEN_ANDROID.add(m.group(1))
for f in sorted(glob.glob(os.path.join(TESTY, '*.kt'))):
    if os.path.basename(f) not in vyrazene:
        projdi(f, True)
        s = re.sub(r'//[^\n]*', '', open(f, encoding='utf-8').read())
        pouzite = sorted(n for n in JEN_ANDROID if re.search(r'\b' + n + r'\b', s))
        if pouzite: chyby.append((f, ['jen pro Android: ' + n for n in pouzite]))

# Regex.escape je v jádru odedávna a na iPhonu prochází, kde se nepoužívá uvnitř (?i: … ) – jen upozornění
vazne = [(f, [n for n in v if not n.startswith('Regex.escape')]) for f, v in chyby]
vazne = [(f, v) for f, v in vazne if v]
for f, v in chyby:
    print(('CHYBA ' if any(not n.startswith('Regex.escape') for n in v) else 'pozor ') + f + ': ' + ', '.join(v))
print('hotovo:', 'v pořádku' if not vazne else f'{len(vazne)} souborů k opravě nebo vyřazení v ios/jadro/build.gradle.kts')
sys.exit(1 if vazne else 0)
