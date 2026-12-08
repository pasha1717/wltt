#!/usr/bin/env python3
"""Puan alanındaki rakamlar için şablon üretir.

Oyun arayüzü Roboto yazı tipini kullanıyor. Rakamlar Roboto'dan çizilir (0-9), böylece
ekran görüntüsünde hiç görülmemiş rakamlar da (örneğin 7) okunabilir.

Kullanım: python3 puan_sablon_uret.py /yol/Roboto-klasoru > ../app/src/main/assets/puan_sablon.txt
Roboto: https://github.com/googlefonts/roboto/releases (roboto-unhinted.zip)
"""
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

W, H = 10, 16  # Kotlin tarafındaki Vision.SAYI_W / SAYI_H ile aynı


def imza(a):
    g = a / max(a.max(), 1) * 255
    im = np.asarray(Image.fromarray(g.astype(np.uint8)).resize((W, H), Image.BILINEAR))
    return im, a.shape[1] / a.shape[0]


def ciz(yol, boyut, rakam):
    f = ImageFont.truetype(yol, boyut)
    im = Image.new("L", (60, 60), 0)
    ImageDraw.Draw(im).text((10, 5), rakam, font=f, fill=255)
    a = np.asarray(im).astype(float)
    r = np.where(a.max(axis=1) > 90)[0]
    c = np.where(a.max(axis=0) > 90)[0]
    return a[r.min():r.max() + 1, c.min():c.max() + 1]


klasor = sys.argv[1]
for agirlik, boyut in (("Light", 20), ("Light", 21), ("Regular", 20), ("Regular", 22)):
    for rakam in "0123456789":
        im, oran = imza(ciz(f"{klasor}/Roboto-{agirlik}.ttf", boyut, rakam))
        print(rakam, f"{oran:.2f}", " ".join(str(int(x)) for x in im.flatten()))
