#!/usr/bin/env python3
"""Nakreslí ikonu ReCaptionu pro počítač: pc/ReCaption.ico (Windows, ReCaption.exe) a pc/ReCaption.icns (Mac).

Stejný motiv jako aplikace pro Android (app/src/main/res/drawable/ic_logo.xml) a aplikace v TV
(`ReCaption-data/tv/obchod-lg/ikony.py`): žlutá dlaždice, tmavá bublina s řečí a v ní žlutý trojúhelník „přehrát“.
Na počítači má dlaždice zaoblené rohy (na Macu navíc volný okraj, jak je u ikon aplikací zvykem).
Okno aplikace kreslí tutéž ikonu samo (src/Ikona.kt) – při změně motivu upravit obojí.

Použití:  python3 pc/ikona.py   (potřebuje knihovnu Pillow; výsledné soubory se commitují)
"""
import os
from PIL import Image, ImageDraw

TADY = os.path.dirname(os.path.abspath(__file__))
ZLUTA, TMAVA = (242, 193, 78, 255), (20, 23, 29, 255)


def ikona(strana, okraj):
    """[okraj] = volné místo kolem dlaždice v podílu strany (Mac 0.1, Windows 0.02)."""
    s = 4 * strana                                   # kreslí se 4× větší a zmenší, ať jsou hrany hladké
    obr = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(obr)
    o = okraj * s
    dl = s - 2 * o                                   # strana dlaždice
    d.rounded_rectangle([o, o, s - o, s - o], radius=dl * 0.2, fill=ZLUTA)
    k = dl / 108.0                                   # souřadnice jako v ic_logo.xml (108 × 108)
    p = lambda body: [(o + x * k, o + y * k) for x, y in body]
    d.rounded_rectangle([o + 20 * k, o + 26 * k, o + 88 * k, o + 72 * k], radius=10 * k, fill=TMAVA)  # bublina
    d.polygon(p([(50, 71), (36, 84), (36, 71)]), fill=TMAVA)                                          # ocásek
    d.polygon(p([(46, 37), (68, 49), (46, 61)]), fill=ZLUTA)                                          # „přehrát“
    return obr.resize((strana, strana), Image.LANCZOS)


if __name__ == "__main__":
    ikona(256, 0.02).save(os.path.join(TADY, "ReCaption.ico"), format="ICO",
                          sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    ikona(1024, 0.1).save(os.path.join(TADY, "ReCaption.icns"), format="ICNS",
                          sizes=[(16, 16), (32, 32), (64, 64), (128, 128), (256, 256), (512, 512), (1024, 1024)])
    print("Hotovo: pc/ReCaption.ico, pc/ReCaption.icns")
